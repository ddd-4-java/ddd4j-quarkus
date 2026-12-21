"""Compare observable contracts, preserving the Maven 3/4 and legacy API boundaries."""
import argparse
import hashlib
import datetime
import uuid
import json
from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
SAMPLES = "ddd4j-quarkus-samples"
PREFIX = "ddd4j-quarkus-sample-"
POLICY = ".github/maintenance-parity.json"
LEGACY = "shouldStillRejectPdfBlockedByLegacyProvider"
DRIVER = "com.mysql.mysql-connector-j-26.10.0.jar"
JDBC = {"jpa", "mybatis", "mybatisplus"}


def compare(reference, current):
    errors = []
    for key in sorted(reference.keys() | current.keys()):
        if reference.get(key) != current.get(key):
            before, after = reference.get(key, []), current.get(key, [])
            errors.append(f"{key}: missing={sorted(set(before) - set(after))[:8]} "
                          f"extra={sorted(set(after) - set(before))[:8]}")
    if errors:
        raise ValueError("\n".join(errors))


def inspect_package(root, name):
    if not (root / "quarkus-run.jar").is_file():
        raise ValueError(f"{name}: missing fast-jar")
    libraries = {}
    families = {}
    drivers = []
    for jar in sorted((root / "lib").rglob("*.jar")):
        # Quarkus names fast-jar libraries groupId.artifactId-version.jar.
        match = re.fullmatch(r"(.+?)-(\d[\w.+-]*)\.jar", jar.name)
        if match:
            key, version = match.groups()
            # Two native classifiers can coexist. They must carry the same Netty release.
            native = re.fullmatch(r"(.+)-((?:osx|linux|windows)-(?:aarch_64|x86_64|aarch64))", version)
            if native and key.startswith("io.netty.") and "native" in key:
                version, classifier = native.groups()
                if families.setdefault(key, version) != version:
                    raise ValueError(f"{name}: conflicting native releases for {key}")
                key += ":" + classifier
            if key in libraries:
                raise ValueError(f"{name}: duplicate {key}: {libraries[key]}, {version}")
            libraries[key] = version
            for family in ("io.micrometer.micrometer-", "org.bouncycastle.bc"):
                if key.startswith(family) and not key.startswith("io.micrometer.micrometer-tracing"):
                    if families.setdefault(family, version) != version:
                        raise ValueError(f"{name}: inconsistent {family} versions")
            if key.startswith(("com.fasterxml.jackson.core.jackson-", "tools.jackson.core.jackson-")):
                # jackson-annotations follows its own minor release train.
                if not key.endswith("annotations"):
                    group = key.split(".core.")[0]
                    if families.setdefault(group, version) != version:
                        raise ValueError(f"{name}: inconsistent {group} modules")
            if key.startswith("com.baomidou.mybatis-plus-") and version != "3.5.18.1":
                raise ValueError(f"{name}: unexpected {jar.name}")
            if key == "redis.clients.jedis" and version != "7.5.3":
                raise ValueError(f"{name}: unexpected {jar.name}")
        with zipfile.ZipFile(jar) as archive:
            for entry in archive.namelist():
                entry = re.sub(r"^META-INF/versions/\d+/", "", entry)
                if entry.endswith(".class") and entry.startswith((
                        "org/springframework/", "io/quarkus/spring/", "org/junit/",
                        "junit/framework/", "org/testcontainers/", "io/quarkus/test/junit/")):
                    raise ValueError(f"{name}: unexpected {entry} in {jar.name}")
                if entry == "com/mysql/cj/jdbc/Driver.class":
                    drivers.append(jar.name)
    if drivers != ([DRIVER] if name in JDBC else []):
        raise ValueError(f"{name}: unexpected Connector/J inventory: {drivers}")
    if not libraries:
        raise ValueError(f"{name}: empty classpath")
    return len(libraries)


def snapshot(root):
    paths = subprocess.check_output(["git", "ls-files", "-z"], cwd=root).decode().split("\0")
    java = [p for p in paths if p.endswith(".java")]

    def read(path):
        return (root / path).read_text(encoding="utf8")

    modules, apps, routes, tests, images, sources = [], [], [], [], [], []

    def visit(path):
        if path in modules:
            raise ValueError(f"duplicate reactor entry: {path}")
        modules.append(path)
        pom = ET.parse(root / path)
        if path.startswith(SAMPLES + "/") and any(
                node.text == "quarkus-maven-plugin"
                for node in pom.findall("./{*}build/{*}plugins/{*}plugin/{*}artifactId")):
            apps.append(Path(path).parent.name.removeprefix(PREFIX))
        for child in pom.findall("./{*}modules/{*}module"):
            visit(str(Path(path).parent / child.text / "pom.xml"))
    visit("pom.xml")
    props = ET.parse(root / "pom.xml")
    legacy = props.findtext("./{*}properties/{*}revision").startswith("3.3.")
    if (props.findtext("./{*}organization/{*}url") != "https://github.com/ddd-4-java"
            or props.findtext("./{*}organization/{*}name") != "DDD4J"):
        raise ValueError("Invalid organization URL")
    ci = read(".github/workflows/ci.yml")
    required = re.findall(r"--require-test\s+([\w.#]+)", ci)
    if legacy:
        required.remove("io.ddd4j.quarkus.validation.FileValidationQuarkusTest#" + LEGACY)
    api = []
    for path in java:
        source = re.sub(r"/\*.*?\*/|^\s*//.*?$", "", read(path), flags=re.S | re.M)
        if "/src/main/" in path:
            if not (legacy and path.endswith("/QuarkusFileUploadAdapter.java")):
                sources.append(path)
            if SAMPLES + "/" in path:
                # Compare HTTP method signatures in addition to paths and verbs.
                for method in re.findall(r'@(?:GET|POST|PUT|PATCH|DELETE)\b(?:[^"{};]|"[^"]*")*?(?=\{)', source):
                    api.append(path + ":" + " ".join(method.split()))
            for annotation in re.findall(r'@(?:Path\s*\([^)]*\)|GET\b|POST\b|PUT\b|PATCH\b|DELETE\b)', source):
                routes.append(path + ":" + annotation.strip())
        if "/src/test/" in path or "/src/lite-test/" in path:
            for method in re.findall(r"@(?:Test|ParameterizedTest|RepeatedTest)\b[^{};]*?\bvoid\s+(\w+)\(", source):
                if legacy and method == LEGACY:
                    continue
                tests.append(path + "#" + method)
        images.extend(re.findall(r'DockerImageName\.parse\("([^"]+)"', source))
    for image in images:
        if image.startswith(("rabbitmq:", "redis:", "eclipse-mosquitto:")) and not re.search(
                r":\d+\.\d+\.\d+(?:-|$)", image):
            raise ValueError("Floating broker image " + image)
    brokers = re.findall(r"^\s*-\s+broker:\s*(\S+)", ci, re.M)
    dependencies = ET.parse(root / "ddd4j-quarkus-dependencies/pom.xml")
    keys = ("quarkus-bom.version", "testcontainers-bom.version", "mysql.version",
            "mybatis-plus.version", "jedis.version")
    for path in ("README.md", "README.en.md"):
        text = read(path)
        for link in ("docs/MAINTENANCE-PARITY.md", "docs/DEPENDENCY-MAINTENANCE.md",
                     "docs/VERSION_STRATEGY.md", "ddd4j-quarkus-samples/README.md", "LICENSE"):
            if link not in text:
                raise ValueError(f"{path}: missing navigation to {link}")
    versions = [k + "=" + dependencies.findtext("./{*}properties/{*}" + k) for k in keys]
    for path in ("README.md", "README.en.md", SAMPLES + "/README.md", "docs/VERSION_STRATEGY.md",
                 "docs/DEPENDENCY-MAINTENANCE.md", "docs/weekly-dependencies.md"):
        text = read(path)
        for link in re.findall(r'(?:\]\(|(?:href|src)=")([^#"\s)]+)', text):
            if ":" not in link and not (root / Path(path).parent / link).exists():
                raise ValueError(f"{path}: missing {link}")
    shared = ["scripts/verify-peer-exchange.sh", SAMPLES + "/src/test/fixtures/order-created.json",
              ".github/workflows/maintenance-parity.yml", SAMPLES + "/scripts/build-auth.sh",
              "ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py",
              "LICENSE", ".github/FUNDING.yml", ".github/dependency-policy.json",
              ".github/workflows/weekly-dependencies.yml", "scripts/security_inventory.py",
              "scripts/security_products.py", "scripts/verify-security-reports.py",
              "scripts/verify-test-reports.py", "scripts/maintenance_parity.py",
              "scripts/verify-jwt-runner.py", SAMPLES + "/scripts/verify-trade-runners.py",
              SAMPLES + "/scripts/verify-order-runners.py"]
    # The scheduled job loads its candidate checker from master for all branches.
    shared.extend(path for path in paths if path.startswith("scripts/dependencies/"))
    hashes = [p + ":" + hashlib.sha256((root / p).read_bytes()).hexdigest() for p in shared]
    if len(apps) != 13 or len(set(brokers)) != 13 or len(modules) != 74:
        raise ValueError(f"Unexpected application/broker/reactor counts {apps} {brokers} {len(modules)}")
    values = dict(api=api, modules=modules, applications=apps, sources=sources, routes=routes, tests=tests,
                  required=required, brokers=brokers, images=images, dependencies=versions, shared=hashes)
    return {k: sorted(v) for k, v in values.items()}


def fingerprints(data):
    return {k: [hashlib.sha256("\n".join(v).encode()).hexdigest()] for k, v in data.items()}


def event_contract(directory):
    """Ignore generated identities only after validating their shape and timezone."""
    placed = json.loads((directory / "placed.json").read_bytes())
    paid = json.loads((directory / "paid.json").read_bytes())
    for message, identifier, timestamp in ((placed, "eventId", "occurredAt"),
                                            (paid, "event-id", "event-timestamp")):
        uuid.UUID(message.pop(identifier))
        value = datetime.datetime.fromisoformat(message.pop(timestamp).replace("Z", "+00:00"))
        if value.tzinfo is None:
            raise ValueError("Wire timestamps require an offset")
    return placed, paid


def main():
    args = argparse.ArgumentParser()
    args.add_argument("--peer", type=Path, help="compare another checkout without executing its code")
    args.add_argument("--packages", action="store_true")
    args.add_argument("--print-policy", action="store_true")
    options = args.parse_args()
    current = snapshot(ROOT)
    if options.print_policy:
        print(json.dumps(fingerprints(current), indent=2))
        return
    compare(json.loads((ROOT / POLICY).read_text()), fingerprints(current))
    if options.peer:
        compare(current, snapshot(options.peer))
        compare(fingerprints(current), json.loads((options.peer / POLICY).read_bytes()))
    print("Verified maintenance contracts", {k: len(v) for k, v in current.items()})
    if options.packages:
        cqrs = ROOT / SAMPLES / (PREFIX + "cqrs")
        if event_contract(cqrs / "target/wire") != event_contract(cqrs / "src/test/resources/peer"):
            raise ValueError("Peer event envelope or historical snapshot changed")
        for app in current["applications"]:
            package = ROOT / SAMPLES / (PREFIX + app) / "target/quarkus-app"
            print(app, inspect_package(package, app), "runtime libraries")


if __name__ == "__main__":
    main()
