import hashlib
import json
import os
import sys
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import security_inventory as inventory


class InventoryTest(unittest.TestCase):
    def test_only_the_verified_spi_product_mismatch_is_corrected(self):
        path = Path(__file__).resolve().parents[2] / ".github/odc-product-mapping.xml"
        rule, = ET.parse(path).getroot()
        self.assertEqual(["notes", "sha1", "cpe"], [n.tag.split("}")[-1] for n in rule])
        self.assertEqual("03ba7e0b75ebad2b40843ac6cb3c47893f563e39", rule[1].text)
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
                with self.assertRaisesRegex(ValueError, "runtime requires"):
                    inventory.prepare(repo)
                Path("target/security-inputs").rmdir()
                with patch.object(inventory, "DRIVER_SHA256", digest):
                    driver = repo / "com/mysql/mysql-connector-j/26.10.0/mysql-connector-j-26.10.0.jar"
                    driver.parent.mkdir(parents=True)
                    driver.write_bytes(file.read_bytes())
                    for scope in ("runtime", "build-test"):
                        path = Path("target/sbom") / scope / "bom.json"
                        mysql = dict(group="com.mysql", name="mysql-connector-j", version="26.10.0",
                                     purl=inventory.DRIVER_PURL)
                        path.write_text(json.dumps({"components": [component, mysql]}))
                    inventory.prepare(repo)
                entries = json.loads(inventory.INVENTORY.read_text())
                self.assertEqual({purl, inventory.DRIVER_PURL}, set(entries))
                self.assertTrue((Path("target/security-inputs") / digest / file.name).exists())
                with self.assertRaises(ValueError):
                    inventory.verify_coverage({"dependencies": [{"sha256": "bad"}]}, entries)
                report = {"dependencies": [{"relatedDependencies": [{"sha256": digest}]}]}
                self.assertEqual(2, inventory.verify_coverage(report, entries))
            finally:
                os.chdir(previous)

    def test_connector_required_in_each_scope_with_exact_version_and_digest(self):
        valid = {"group": "com.mysql", "name": "mysql-connector-j", "version": "26.10.0",
                 "purl": "pkg:maven/com.mysql/mysql-connector-j@26.10.0?type=jar"}
        for scope in ("runtime", "build-test"):
            inventory.check_connector(scope, [valid])
            for bad in [[], [dict(valid, version="26.7.0")], [valid, dict(valid, version="27.1.0")],
                        [dict(valid, purl=valid["purl"].replace("26.10", "26.7"))]]:
                with self.assertRaises(ValueError):
                    inventory.check_connector(scope, bad)
        with self.assertRaises(ValueError):
            inventory.check_driver_hash(valid["purl"], "0" * 64)
