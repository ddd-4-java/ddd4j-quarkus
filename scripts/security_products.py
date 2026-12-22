"""Check unmodified Dependency-Check evidence before mapping any ambiguous product."""
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from security_inventory import INVENTORY, TARGET, verify_coverage

RULES = Path(__file__).resolve().parents[1] / ".github/odc-product-identities.json"
RAW = TARGET / "odc-raw/dependency-check-report.json"
OUTPUT = TARGET / "odc-product-mapping.xml"


def matches(finding, product):
    for entry in finding.get("vulnerableSoftware", []):
        item = entry["software"]
        if (item.get("vulnerabilityIdMatched") == "true"
                and item["id"].startswith("cpe:2.3:a:" + product + ":")):
            yield item["id"]


def distinct_product(product, issue, inventory):
    """Fail closed on new advisories where CPE alone cannot distinguish the implementation."""
    description = issue["description"]
    if product == "sun:java_se":
        # Only the reviewed Java SE runtime matches. Any new finding blocks this mapping.
        return ("Sun Java SE" in description and issue["name"] in {
            "CVE-2009-2475", "CVE-2009-2476", "CVE-2009-2676", "CVE-2009-2689", "CVE-2009-2690",
            "CVE-2009-2716", "CVE-2009-2717", "CVE-2009-2719", "CVE-2009-2720",
        } and all(item["software"]["id"].startswith("cpe:2.3:a:sun:java_se:")
                  for item in issue["vulnerableSoftware"] if item["software"].get("vulnerabilityIdMatched") == "true"))
    if product == "jetbrains:kotlin":
        return ("unsafe deserialization in the build cache metadata" in description
                and not any("kotlin-gradle-plugin" in p or "kotlin-compiler" in p for p in inventory))
    if product in ("opentelemetry:opentelemetry", "eclipse:paho_mqtt"):
        return all(cpe.split(":")[10] in ("go", "node.js", ".net", r"c\+\+") for cpe in matches(issue, product))
    if product == "google:protobuf":
        return "google.protobuf.json_format.ParseDict() in Python" in description
    if product == "apache:rocketmq":
        return ("NameServer" in description or
                "could potentially acquire the administrator's account and password through specific interfaces"
                in description)
    if product == "apache:kafka":
        return "implementation of the CONSUMER_GROUP_DESCRIBE (69) API" in description
    return product in {"1e:platform", "mysql:mysql", "postgresql:postgresql", "prometheus:prometheus",
                       "utils_project:utils", "hibernate:hibernate-validator", "mybatis:mybatis",
                       "apache:shiro", "redisson:redisson", "netty:netty", "scala-lang:scala"}


def corrections(report, inventory, rules):
    if report.get("analysisExceptions"):
        raise ValueError("Unfiltered analysis failed")
    verify_coverage(report, inventory)
    for dep in report["dependencies"]:
        digest = dep.get("sha256")
        if digest not in rules or not dep.get("vulnerabilities"):
            continue
        entry = rules[digest]
        if entry["file"] != dep["fileName"] or not re.fullmatch("[a-f0-9]{40}", dep["sha1"]):
            raise ValueError("Unexpected product identity for " + entry["file"])
        for product, reason in entry["products"].items():
            if product == "sun:java_se":
                purl = entry.get("purl", "")
                if (not purl.startswith("pkg:maven/net.java.dev.jna/")
                        or inventory.get(purl, {}).get("sha256") != digest):
                    continue
            issues = [v for v in dep.get("vulnerabilities", []) if any(matches(v, product))]
            if issues and all(distinct_product(product, v, inventory) for v in issues):
                yield dep, product, reason, issues


def compare(raw, report, inventory):
    allowed = {(dep["sha256"], v["name"]) for dep, _, _, issues in
               corrections(raw, inventory, json.loads(RULES.read_bytes())) for v in issues}
    def findings(data):
        return {(dep.get("sha256"), v["name"]) for dep in data["dependencies"]
                for v in dep.get("vulnerabilities", [])}
    removed = findings(raw) - findings(report)
    if removed - allowed:
        raise ValueError("Unexplained change in raw vulnerability results: " + str(sorted(
            v for _, v in removed - allowed)[:10]))
    return len(removed)


def intermediate():
    return RAW.parent.with_name("odc-intermediate") / RAW.name


def audit(report, inventory):
    # A newly exposed CPE must be explained separately from the original match.
    raw = json.loads(RAW.read_bytes())
    first = json.loads(intermediate().read_bytes())
    return compare(raw, first, inventory) + compare(first, report, inventory)


def scan(command, destination):
    # The inherited plugin configuration pins outputDirectory, even with -Dodc.outputDirectory.
    generated = RAW.parent.with_name("dependency-check")
    if destination.parent.exists() or generated.exists():
        raise ValueError("Stale security output")
    result = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    threshold = b"identified with vulnerabilities that have a CVSS score greater than or equal to '7.0'"
    if result.returncode and (result.returncode != 1 or threshold not in result.stdout):
        raise ValueError("Unfiltered Dependency-Check could not finish")
    if generated.is_symlink() or not (generated / RAW.name).is_file():
        raise ValueError("Missing unfiltered Dependency-Check output")
    generated.rename(destination.parent)
    raw = json.loads(destination.read_bytes())
    if result.returncode and not any(d.get("vulnerabilities") for d in raw["dependencies"]):
        raise ValueError("No evidence for the raw threshold failure")
    return raw


def extend_mapping(root, raw, inventory, rules, seen):
    for dep, product, reason, issues in corrections(raw, inventory, rules):
        key = dep["sha1"], product
        if product == "hibernate:hibernate-validator" or key in seen:
            continue
        seen.add(key)
        node = ET.SubElement(root, "suppress")
        ET.SubElement(node, "notes").text = reason
        ET.SubElement(node, "sha1").text = dep["sha1"]
        ET.SubElement(node, "cpe", regex="true").text = "^cpe:/a:" + re.escape(product) + "(:.*)?$"
        print("Product correction:", dep["fileName"], product, len(issues), reason)
    ET.ElementTree(root).write(OUTPUT, encoding="utf-8", xml_declaration=True)


def prepare_mapping(command):
    if OUTPUT.exists() or intermediate().parent.exists():
        raise ValueError("Stale security output")
    namespace = "https://jeremylong.github.io/DependencyCheck/dependency-suppression.1.3.xsd"
    ET.register_namespace("", namespace)
    root = ET.parse(RULES.with_name("odc-product-mapping.xml")).getroot()
    inventory = json.loads(INVENTORY.read_bytes())
    rules = json.loads(RULES.read_bytes())
    seen = set()
    raw = scan(command, RAW)
    extend_mapping(root, raw, inventory, rules, seen)
    # ODC may identify a second product only after the first wrong CPE is removed.
    first = scan([*command, "-DsuppressionFile=" + str(OUTPUT.resolve())], intermediate())
    compare(raw, first, inventory)
    extend_mapping(root, first, inventory, rules, seen)


if __name__ == "__main__":
    prepare_mapping(sys.argv[1:])
