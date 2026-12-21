import json
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import security_products as products


class ProductTest(unittest.TestCase):
    def test_mapping_needs_exact_file_digest_product_and_applicability(self):
        sha = "a" * 64
        dependency = dict(sha256=sha, sha1="b" * 40, fileName="api.jar")
        inventory = {"api": dict(sha256=sha, type="jar")}
        product = "opentelemetry:opentelemetry"
        mapping = {sha: dict(file="api.jar", products={product: "Java library"})}
        def issue(target):
            cpe = "cpe:2.3:a:" + product + ":*:*:*:*:*:" + target + ":*:*"
            return dict(name="test", description="case", vulnerableSoftware=[
                dict(software=dict(id=cpe, vulnerabilityIdMatched="true"))])

        def check(issues, rules=mapping):
            return list(products.corrections(dict(dependencies=[
                dict(dependency, vulnerabilities=issues)]), inventory, rules))

        self.assertEqual(1, len(check([issue("go"), issue("node.js"), issue(".net"), issue(r"c\+\+")])))
        self.assertFalse(check([issue("go"), issue("java")]))
        self.assertFalse(check([issue("*")]))
        self.assertFalse(check([issue("go")], {}))
        self.assertFalse(check([issue("go")], {sha: dict(file="api.jar", products={"other": "bad"})}))
        with self.assertRaises(ValueError):
            check([issue("go")], {sha: dict(file="wrong", products={})})
        with patch.object(products, "RAW") as raw, patch.object(products, "RULES") as rules:
            raw.read_bytes.return_value = json.dumps(dict(dependencies=[
                dict(dependency, vulnerabilities=[issue("java")])]))
            rules.read_bytes.return_value = json.dumps(mapping)
            with self.assertRaisesRegex(ValueError, "Unexplained"):
                products.compare(json.loads(raw.read_bytes()), dict(dependencies=[dependency]), inventory)

    def test_actual_mybatis_adapter_cannot_match_the_engine_or_an_unknown_digest(self):
        rules = json.loads(products.RULES.read_bytes())
        adapters = [(digest, rule["file"]) for digest, rule in rules.items()
                    if rule["file"].startswith("ddd4j-data-mybatis-") and "mybatis:mybatis" in rule["products"]]
        self.assertTrue(adapters)
        issue = dict(name="adapter", description="engine", vulnerableSoftware=[
            dict(software=dict(id="cpe:2.3:a:mybatis:mybatis:*:*:*:*:*:*:*:*",
                               vulnerabilityIdMatched="true"))])

        def matches(name, digest):
            dep = dict(fileName=name, sha256=digest, sha1="a" * 40, vulnerabilities=[issue])
            inventory = {name: dict(type="jar", sha256=digest)}
            return list(products.corrections(dict(dependencies=[dep]), inventory, rules))

        for digest, name in adapters:
            self.assertEqual(["mybatis:mybatis"], [entry[1] for entry in matches(name, digest)])
            with self.assertRaisesRegex(ValueError, "Unexpected product identity"):
                matches("mybatis-3.5.19.jar", digest)
            self.assertFalse(matches(name, "0" * 64))

    def test_spring_security_is_not_enough_to_prove_the_framework_version(self):
        description = "Spring Framework version 5.0.5 when used in combination with any versions"
        def applicable(version, text=description):
            return products.distinct_product("pivotal_software:spring_security",
                dict(description=text), {"pkg:maven/org.springframework/spring-core@" + version + "?type=jar"})
        self.assertFalse(applicable("5.0.5"))
        self.assertFalse(applicable("7.0.12", "Other vulnerability"))
        self.assertFalse(applicable("7.0.12"))

    def test_isolate_parent_pom_report_before_final_scan(self):
        import tempfile
        import xml.etree.ElementTree as ET
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            raw = directory / "odc-raw/dependency-check-report.json"
            output = directory / "mapping.xml"
            generated = directory / "dependency-check/dependency-check-report.json"
            inventory = directory / "inputs.json"
            inventory.write_text(json.dumps({"a": dict(type="jar", sha256="a" * 64)}))
            report = json.dumps(dict(dependencies=[dict(sha256="a" * 64)]))
            command = [sys.executable, "-c",
                       "from pathlib import Path; f=Path(" + repr(str(generated)) +
                       "); f.parent.mkdir(); f.write_text(" + repr(report) + ")"]
            with patch.multiple(products, RAW=raw, OUTPUT=output, INVENTORY=inventory):
                products.prepare_mapping(command)
                self.assertEqual(report, raw.read_text())
                self.assertEqual(report, products.intermediate().read_text())
                self.assertFalse(generated.parent.exists())
                self.assertTrue(ET.parse(output).getroot().tag.endswith("suppressions"))
                with self.assertRaisesRegex(ValueError, "Stale"):
                    products.prepare_mapping(command)
