#!/usr/bin/env python3
"""Verify Quarkus BOM ownership in every reactor leaf effective model."""
from __future__ import annotations
import hashlib
import os, subprocess, sys, tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

Coordinate = tuple[str, str, str, str]

def parse(path: Path) -> ET.Element:
    root = ET.parse(path).getroot()
    for node in root.iter(): node.tag = node.tag.rsplit("}", 1)[-1]
    return root

def value(node: ET.Element, name: str, default: str = "") -> str:
    child = node.find(name)
    return default if child is None or child.text is None else child.text.strip()

def coordinate(node: ET.Element) -> Coordinate:
    return value(node, "groupId"), value(node, "artifactId"), value(node, "type", "jar"), value(node, "classifier")

def project_key(project: ET.Element) -> tuple[str, str]:
    parent = project.find("parent")
    group_id = value(project, "groupId") or (value(parent, "groupId") if parent is not None else "")
    return group_id, value(project, "artifactId")

def index_projects(projects: list[ET.Element]) -> dict[tuple[str, str], ET.Element]:
    result: dict[tuple[str, str], ET.Element] = {}
    for project in projects:
        key = project_key(project)
        if key in result:
            raise ValueError(f"Duplicate reactor project coordinate: {key[0]}:{key[1]}")
        result[key] = project
    return result

def versions(nodes: list[ET.Element]) -> dict[Coordinate, str]:
    result: dict[Coordinate, str] = {}
    for node in nodes:
        key, version = coordinate(node), value(node, "version")
        if all(key[:2]) and version and key not in result: result[key] = version
    return result

def managed_versions(path: Path) -> dict[Coordinate, str]:
    return versions(parse(path).findall("dependencyManagement/dependencies/dependency"))

def reactor_leaves(repository: Path) -> list[Path]:
    visited: set[Path] = set(); leaves: list[Path] = []
    def visit(pom: Path) -> None:
        pom = pom.resolve()
        if pom in visited: return
        visited.add(pom)
        modules = [node.text.strip() for node in parse(pom).findall("modules/module") if node.text]
        if not modules:
            if value(parse(pom), "packaging", "jar") != "pom": leaves.append(pom)
            return
        for module in modules:
            child = pom.parent / module / "pom.xml"
            if not child.is_file(): raise RuntimeError(f"Missing reactor module POM: {child}")
            visit(child)
    visit(repository / "pom.xml")
    return leaves

def maven_args(repository: Path) -> list[str]:
    ci_repository = os.environ.get("DDD4J_QUARKUS_CI_REPO")
    if ci_repository:
        return ["-U", f"-Dmaven.repo.local={ci_repository}"]
    return []

def run_maven(repository: Path, args: list[str], *goals: str) -> subprocess.CompletedProcess[str]:
    return subprocess.run([str(repository / "mvnw"), *args, *goals], cwd=repository, check=True, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)

DRIVER = ("com.mysql", "mysql-connector-j", "jar", "")
BASE_VERSION = "26.7.0"
BUILD_VERSION = "26.10.0"
PLATFORM = "3.40.2.1"
REFERENCE = "4.0.2.1"
BOM_DIGESTS = {
    PLATFORM: "b1a77096a9e4c18cbf394f42b9a7147084eeaf069a8434c33c4f0f26217d2148",
    REFERENCE: "7caf8273661208986f046b3129b08ff885a5ead90623f0efe052d835abe9b997",
}


def official_bom(local_repository: Path, version: str) -> dict[Coordinate, str]:
    path = local_repository / "io/quarkus/platform/quarkus-bom" / version / f"quarkus-bom-{version}.pom"
    if hashlib.sha256(path.read_bytes()).hexdigest() != BOM_DIGESTS[version]:
        raise ValueError(f"Unexpected Quarkus platform BOM digest for {version}")
    return managed_versions(path)


def build_platform(base, reference):
    if base.get(DRIVER) != BASE_VERSION or reference.get(DRIVER) != BUILD_VERSION:
        raise ValueError("Review the official Connector/J versions before updating the baseline")
    return {**base, DRIVER: BUILD_VERSION}


def mismatches(platform, managed, direct):
    failures = []
    for key, expected in platform.items():
        for kind, actual in (("managed", managed), ("direct", direct)):
            if kind == "direct" and key not in actual:
                continue
            if actual.get(key) != expected:
                failures.append(f"{kind} {':'.join(key)} expected={expected} actual={actual.get(key)}")
    return failures


def verify_model(repository, leaves, revision, aggregate, platform):
    projects = index_projects(aggregate.findall("project"))
    failures = []
    for leaf in leaves:
        path = leaf.relative_to(repository)
        model = projects.get(project_key(parse(leaf)))
        if model is None:
            failures.append(f"{path}: current reactor effective model is missing")
            continue
        if value(model, "version") != revision:
            failures.append(f"{path}: expected reactor revision {revision}, actual={value(model, 'version')}")
        managed = versions(model.findall("dependencyManagement/dependencies/dependency"))
        direct = versions(model.findall("dependencies/dependency"))
        failures.extend(f"{path}: {issue}" for issue in mismatches(platform, managed, direct))
    return failures


def resolve_boms(repository: Path, args: list[str]) -> None:
    # A non-recursive root evaluation may resolve neither BOM in an empty repository.
    # Fetch only the two signed-off POMs. Quarkus 4 must not enter the reactor.
    for version in (PLATFORM, REFERENCE):
        run_maven(repository, args, "-q", "-N", "org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get",
                  f"-Dartifact=io.quarkus.platform:quarkus-bom:{version}:pom", "-Dtransitive=false")


def local_repository(repository: Path, args: list[str]) -> Path:
    # A fresh Maven 3 cache does not have the reactor BOM yet. Evaluate only the root.
    evaluated = run_maven(repository, args, "-q", "-N", "-f", str(repository / "pom.xml"),
                          "help:evaluate", "-Dexpression=settings.localRepository", "-DforceStdout")
    # Maven 4 may prefix stdout. Preserve whitespace inside the repository path.
    line = evaluated.stdout.strip().splitlines()[-1]
    return Path(line.removeprefix("[INFO] ").removeprefix("[stdout] "))


def main() -> int:
    module = Path(__file__).resolve().parents[3]; repository = module.parent; pom = module / "pom.xml"
    root = parse(pom); properties = root.find("properties"); assert properties is not None
    quarkus_version = value(properties, "quarkus-bom.version")
    imports = [(value(node, "groupId"), value(node, "artifactId")) for node in root.findall("dependencyManagement/dependencies/dependency") if value(node, "type", "jar") == "pom" and value(node, "scope") == "import"]
    if not imports or imports[0] != ("io.quarkus.platform", "quarkus-bom"):
        print(f"Quarkus BOM must be the first imported BOM; found {imports[:3]}", file=sys.stderr); return 1
    if quarkus_version != PLATFORM or value(properties, "mysql.version") != BUILD_VERSION:
        raise ValueError("Unexpected platform or Connector/J property")
    args = maven_args(repository)
    leaves = reactor_leaves(repository)
    if not leaves:
        raise ValueError("Empty reactor")
    resolve_boms(repository, args)
    cache = local_repository(repository, args)
    base = official_bom(cache, PLATFORM)
    actual = build_platform(base, official_bom(cache, REFERENCE))
    with tempfile.TemporaryDirectory(prefix="ddd4j-quarkus-bom-") as temp_dir:
        for mode, platform, flags in (("baseline", base, [f"-Dmysql.version={BASE_VERSION}"]),
                                      ("build", actual, [])):
            output = Path(temp_dir) / f"{mode}.xml"
            run_maven(repository, args, "-q", "-f", str(repository / "pom.xml"),
                      *flags, "help:effective-pom", f"-Doutput={output}")
            # Keep the complete platform contract and additionally verify shared non-platform libraries.
            expected = dict(platform)
            for artifact in ("core", "annotation", "extension", "jsqlparser", "jsqlparser-common"):
                expected[("com.baomidou", "mybatis-plus-" + artifact, "jar", "")] = "3.5.18.1"
            expected[("redis.clients", "jedis", "jar", "")] = "7.5.3"
            failures = verify_model(repository, leaves, value(properties, "revision"), parse(output), expected)
            if failures:
                print(f"BOM arbitration failures ({mode}):", *failures, sep="\n  ", file=sys.stderr)
                return 1
            print(f"BOM arbitration verified in {len(leaves)} reactor leaves: Quarkus {quarkus_version}, "
                  f"Testcontainers 2.0.5, {mode} Connector/J {platform[DRIVER]}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
