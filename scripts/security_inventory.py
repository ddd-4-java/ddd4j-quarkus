"""Resolve both CycloneDX scopes to actual Maven artifacts, including classifiers."""
import hashlib
import json
import os
import re
import shutil
import zipfile
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

TARGET = Path("target")
INVENTORY = TARGET / "security-inputs.json"
SPI = "io.quarkus:quarkus-hibernate-validator-spi"


def sha256(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


DRIVER_PURL = "pkg:maven/com.mysql/mysql-connector-j@26.10.0?type=jar"
DRIVER_SHA256 = "cef70caf532833c9ab8f41f74773ce22c08bf503fad215c9c2ee1e9db87e759e"


def check_connector(scope, components):
    drivers = [item for item in components
               if (item["group"], item["name"]) in {("com.mysql", "mysql-connector-j"),
                                                    ("mysql", "mysql-connector-java")}
               or item["purl"].startswith("pkg:maven/com.mysql/mysql-connector-j@")]
    if len(drivers) != 1 or any(drivers[0][key] != expected for key, expected in (
            ("group", "com.mysql"), ("name", "mysql-connector-j"),
            ("version", "26.10.0"), ("purl", DRIVER_PURL))):
        raise ValueError(f"{scope} requires exactly one Connector/J 26.10.0")


def check_driver_hash(purl, digest):
    if purl == DRIVER_PURL and digest != DRIVER_SHA256:
        raise ValueError("Unexpected Connector/J binary")


def prepare(repository):
    inputs = TARGET / "security-inputs"
    inputs.mkdir(exist_ok=False)
    inventory = {}
    for scope in ("runtime", "build-test"):
        components = json.loads((TARGET / "sbom" / scope / "bom.json").read_text())["components"]
        if not components:
            raise ValueError("Empty " + scope + " SBOM")
        check_connector(scope, components)
        for component in components:
            group, artifact, version = (component[key] for key in ("group", "name", "version"))
            purl = component["purl"]
            if group + ":" + artifact in {
                "com.github.docker-java:docker-java-transport-zerodep",
                "io.github.aliyunmq:rocketmq-logback-classic",
                "io.grpc:grpc-netty-shaded",
            }:
                raise ValueError("Unmanaged embedded libraries reintroduced by " + purl)
            query = parse_qs(urlsplit(purl).query)
            kind = query.get("type", ["jar"])[0]
            classifier = query.get("classifier", [""])[0]
            for part in (group, artifact, version, classifier or "default"):
                if not re.fullmatch(r"[A-Za-z0-9_][A-Za-z0-9_.+-]*", part) or ".." in part:
                    raise ValueError("Unexpected Maven coordinate")
            if kind not in ("jar", "pom"):
                raise ValueError("Unmapped artifact type for " + purl)
            basename = artifact + "-" + version + ("-" + classifier if classifier else "") + "." + kind
            file = repository.joinpath(*group.split("."), artifact, version, basename)
            if not file.is_file() or not file.resolve().is_relative_to(repository):
                raise ValueError("Unresolved installed component " + purl)
            digest = sha256(file)
            check_driver_hash(purl, digest)
            hashes = {h["alg"]: h["content"] for h in component.get("hashes", [])}
            if hashes.get("SHA-256", digest) != digest:
                raise ValueError("SBOM and installed artifact differ for " + purl)
            if purl in inventory:
                if inventory[purl]["sha256"] != digest:
                    raise ValueError("Ambiguous component " + purl)
                continue
            inventory[purl] = {"sha256": digest, "type": kind}
            if kind == "pom":
                continue
            if group + ":" + artifact == SPI:
                with zipfile.ZipFile(file) as archive:
                    if any("org/hibernate/validator/" in name for name in archive.namelist()):
                        raise ValueError("Re-evaluate Quarkus SPI product identification")
            dest = inputs / digest / basename
            dest.parent.mkdir(exist_ok=True)
            if not dest.exists():
                shutil.copyfile(file, dest)
            if sha256(dest) != digest:
                raise ValueError("Staged artifact checksum failure")
    INVENTORY.write_text(json.dumps(inventory, sort_keys=True))
    print("Resolved CycloneDX components:", len(inventory))


def verify_coverage(report, inventory):
    seen = set()
    for dep in report["dependencies"]:
        for item in (dep, *dep.get("relatedDependencies", [])):
            if item.get("sha256"):
                seen.add(item["sha256"].lower())
    jars = {key: value["sha256"] for key, value in inventory.items() if value["type"] == "jar"}
    missing = sorted(purl for purl, digest in jars.items() if digest not in seen)
    if not jars or missing:
        raise ValueError(f"Dependency-Check missed {len(missing)} of {len(jars)} JARs: {missing[:12]}")
    print("Verified scanned JARs:", len(jars))
    return len(jars)


if __name__ == "__main__":
    prepare(Path(os.environ["DDD4J_QUARKUS_CI_REPO"]).resolve())
