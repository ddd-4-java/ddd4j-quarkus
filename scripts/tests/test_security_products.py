import json
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import security_products as products


class ProductTest(unittest.TestCase):
    def test_java_se_identity_requires_reviewed_jna_bytes_inventory_and_advisory(self):
        rules = json.loads(products.RULES.read_bytes())
        jars = {"jna-5.8.0.jar": "jna@5.8.0", "jna-jpms-5.19.1.jar": "jna-jpms@5.19.1"}
        identities = [(digest, entry["file"]) for digest, entry in rules.items()
                      if "sun:java_se" in entry["products"]]
        self.assertEqual(sorted(jars), sorted(name for _, name in identities))
        for digest, name in identities:
            purl = "pkg:maven/net.java.dev.jna/" + jars[name] + "?type=jar"
            inventory = {purl: dict(type="jar", sha256=digest)}
            issue = dict(name="CVE-2009-2476", description="JMX implementation in Sun Java SE 5.0",
                         vulnerableSoftware=[dict(software=dict(id="cpe:2.3:a:sun:java_se:*:14:*:*:*:*:*:*",
                                                              vulnerabilityIdMatched="true"))])

            def resolve(issues, jar_sha=digest, jar_name=name, items=inventory):
                dep = dict(sha256=jar_sha, sha1="b" * 40, fileName=jar_name, vulnerabilities=issues)
                return list(products.corrections(dict(dependencies=[dep]), items, rules))

            self.assertEqual(["sun:java_se"], [entry[1] for entry in resolve([issue])])
            self.assertFalse(resolve([issue, dict(issue, name="CVE-2099-0001")]))
            self.assertFalse(resolve([dict(issue, description="JNA native library")]))
            self.assertFalse(resolve([issue], items={"jdk": inventory[purl]}))
            self.assertFalse(resolve([issue], "f" * 64, items={purl: dict(type="jar", sha256="f" * 64)}))
            with self.assertRaisesRegex(ValueError, "Unexpected product identity"):
                resolve([issue], jar_name="rt.jar")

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

    def test_mybatis_sample_mapping_requires_known_archive_modes_and_exact_identity(self):
        rules = json.loads(products.RULES.read_bytes())
        product = "mybatis:mybatis"
        issue = dict(name="sample", description="engine", vulnerableSoftware=[
            dict(software=dict(id="cpe:2.3:a:mybatis:mybatis:*:*:*:*:*:*:*:*",
                               vulnerabilityIdMatched="true"))])

        def matches(name, digest):
            dep = dict(fileName=name, sha256=digest, sha1="a" * 40, vulnerabilities=[issue])
            inventory = {name: dict(type="jar", sha256=digest)}
            return list(products.corrections(dict(dependencies=[dep]), inventory, rules))

        for module in ("mybatis", "infrastructure-mybatis"):
            name = f"ddd4j-quarkus-sample-{module}-3.3.x.20260630-SNAPSHOT.jar"
            digests = [key for key, rule in rules.items() if rule["file"] == name]
            # Archive modes from local umask 077 and GitHub umask 022.
            self.assertEqual(2, len(digests), name)
            for digest in digests:
                self.assertRegex(digest, "^[0-9a-f]{64}$")
                self.assertEqual({product}, set(rules[digest]["products"]))
                self.assertEqual([product], [item[1] for item in matches(name, digest)])
                with self.assertRaisesRegex(ValueError, "Unexpected product identity"):
                    matches("mybatis-3.5.19.jar", digest)
            self.assertFalse(matches(name, "0" * 64))
        self.assertFalse(matches("mybatis-3.5.19.jar",
                                 "93eea616ae355751bd5fbabb57f0732713fbe79f3196f33c51a0aeeb4255862a"))
        self.assertFalse(matches("mybatis-plus-core-3.5.18.1.jar",
                                 "705ff1114c45b8e76f7aefaf2a1598609e7f9c607f087e57c465453e25fe0032"))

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
