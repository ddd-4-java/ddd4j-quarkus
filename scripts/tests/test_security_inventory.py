import hashlib
import json
import os
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import security_inventory as inventory


class InventoryTest(unittest.TestCase):
    def test_only_the_verified_spi_product_mismatch_is_corrected(self):
        path = Path(__file__).resolve().parents[2] / ".github/odc-product-mapping.xml"
        rule, = ET.parse(path).getroot()
        self.assertEqual(["notes", "sha1", "cpe"], [n.tag.split("}")[-1] for n in rule])
        self.assertEqual("9839d9de4a98042185ee82c2132db8ceaac37989", rule[1].text)
        self.assertEqual("^cpe:/a:hibernate:hibernate-validator(:.*)?$", rule[2].text)
        self.assertEqual({"regex": "true"}, rule[2].attrib)

    def test_classifier_and_coverage(self):
        with tempfile.TemporaryDirectory() as temp:
            previous = Path.cwd()
            os.chdir(temp)
            try:
                repo = Path("repo").resolve()
                file = repo / "example/app/1/app-1-linux.jar"
                file.parent.mkdir(parents=True)
                file.write_bytes(b"fixture")
                digest = hashlib.sha256(file.read_bytes()).hexdigest()
                purl = "pkg:maven/example/app@1?classifier=linux&type=jar"
                component = dict(group="example", name="app", version="1", purl=purl,
                                 hashes=[{"alg": "SHA-256", "content": digest}])
                for scope in ("runtime", "build-test"):
                    path = Path("target/sbom") / scope / "bom.json"
                    path.parent.mkdir(parents=True)
                    path.write_text(json.dumps({"components": [component]}))
                inventory.prepare(repo)
                entries = json.loads(inventory.INVENTORY.read_text())
                self.assertEqual([purl], list(entries))
                self.assertTrue((Path("target/security-inputs") / digest / file.name).exists())
                with self.assertRaises(ValueError):
                    inventory.verify_coverage({"dependencies": [{"sha256": "bad"}]}, entries)
                report = {"dependencies": [{"relatedDependencies": [{"sha256": digest}]}]}
                self.assertEqual(1, inventory.verify_coverage(report, entries))
            finally:
                os.chdir(previous)
