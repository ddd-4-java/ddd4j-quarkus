"""Validate the seven public reports before uploading any of them."""
import hashlib
import json
import os
import re
import xml.etree.ElementTree as ET
from pathlib import Path

from security_products import audit
from security_inventory import INVENTORY, verify_coverage

ROOT = Path("target")
CREDENTIALS = re.compile(
    rb"(?i)https?://[^/\s<>\"@]+:[^/\s<>\"@]+@|<password>|-----BEGIN [^<]*PRIVATE KEY-----"
    rb"|(?:authorization|api[_-]?key)[\"']?\s*[:=]\s*[\"']?[a-z0-9_./+-]{12,}"
)


def read(name):
    path = ROOT / name
    if path.resolve() != path.absolute() or not path.is_file():
        raise ValueError(f"Missing or linked report {name}")
    data = path.read_bytes()
    if not data.strip() or CREDENTIALS.search(data):
        raise ValueError(f"Empty or unsafe report {name}")
    hashes[name] = hashlib.sha256(data).hexdigest()
    return data


def require(condition, description):
    if not condition:
        raise ValueError(f"Invalid security evidence: {description}")


hashes = {}
prefix = "dependency-check/dependency-check-report."
require(b"<html" in read(prefix + "html").lower(), "HTML")
report = json.loads(read(prefix + "json"))
dependencies = report.get("dependencies")
require(isinstance(dependencies, list) and dependencies, "dependency inventory")
require(not report.get("analysisExceptions"), "analysis errors")
sarif = json.loads(read(prefix + "sarif"))
require(sarif.get("version") == "2.1.0" and sarif.get("runs"), "SARIF")
for run in sarif["runs"]:
    require(run["tool"]["driver"]["name"] and isinstance(run["results"], list), "SARIF results")

from security_boundary import check_component

counts = {}
components = set()
for scope in ("runtime", "build-test"):
    stem = "sbom/" + scope + "/bom."
    bom = json.loads(read(stem + "json"))
    require(bom.get("bomFormat") == "CycloneDX" and isinstance(bom.get("components"), list)
            and bom["components"], scope)
    xml = ET.fromstring(read(stem + "xml"))
    require(xml.tag.split("}")[-1] == "bom" and xml.findall("./{*}components/{*}component"), scope)
    for component in bom["components"]:
        check_component(component["purl"])
    components.update(c["purl"] for c in bom["components"])
    counts[scope] = len(bom["components"])
require(counts["build-test"] >= counts["runtime"], "build/test scope")
inventory = json.loads(INVENTORY.read_text())
require(set(inventory) == components, "SBOM/scan inventory mismatch")
scanned = verify_coverage(report, inventory)
manifest = {"productCorrections": audit(report, inventory), "scannedJars": scanned, "sha": os.environ["GITHUB_SHA"], "run": os.getenv("GITHUB_RUN_ID"),
            "attempt": os.getenv("GITHUB_RUN_ATTEMPT"), "sha256": hashes,
            "components": counts, "dependencies": len(dependencies)}
(ROOT / "security-manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
print("Validated security reports", counts, "dependencies", len(dependencies))
