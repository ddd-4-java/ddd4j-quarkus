import importlib.util
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SAMPLES = ROOT / "ddd4j-quarkus-samples"
PREFIX = "ddd4j-quarkus-sample-"


class TradeSamplesTest(unittest.TestCase):
    def test_apps_use_technology_names_and_shared_modules(self):
        modules = [m.text for m in ET.parse(SAMPLES / "pom.xml").findall("{*}modules/{*}module")]
        for name in ("panache", "cqrs", "satoken", "shiro", "jpa", "mybatis", "mybatisplus",
                     "r2dbc", "jwt", "auth-common", "testkit"):
            with self.subTest(name=name):
                artifact = PREFIX + name
                self.assertEqual(1, modules.count(artifact))
                self.assertEqual(artifact, ET.parse(SAMPLES / artifact / "pom.xml").findtext("{*}artifactId"))

    def test_panache_adapter_does_not_import_the_host(self):
        root = ET.parse(SAMPLES / (PREFIX + "infrastructure-panache") / "pom.xml")
        dependencies = {dep.findtext("{*}artifactId") for dep in root.findall("{*}dependencies/{*}dependency")}
        self.assertIn("ddd4j-data-mq-store-panache", dependencies)
        for name in ("adapter-http", "app", "bootstrap", "panache"):
            self.assertNotIn(PREFIX + name, dependencies)

    def test_ci_runs_packaged_trade_apps(self):
        script = "ddd4j-quarkus-samples/scripts/verify-trade-runners.py"
        self.assertIn("python3 -B " + script, (ROOT / ".github/workflows/ci.yml").read_text())
        self.assertTrue((ROOT / script).is_file())
        self.assertTrue((SAMPLES / "scripts/trade_mysql.py").is_file())

    def test_auth_modes_share_hosts_and_keep_separate_artifacts(self):
        modules = {m.text for m in ET.parse(SAMPLES / "pom.xml").findall("{*}modules/{*}module")}
        for backend in ("satoken", "shiro"):
            with self.subTest(backend=backend):
                self.assertNotIn(PREFIX + "auth-" + backend, modules)
                pom = ET.parse(SAMPLES / (PREFIX + backend) / "pom.xml")
                profiles = {p.findtext("{*}id"): p for p in pom.findall("{*}profiles/{*}profile")}
                lite = profiles["auth-lite"]
                self.assertEqual("uber-jar", lite.findtext("{*}properties/{*}quarkus.package.jar.type"))
                self.assertEqual("target/auth-lite", lite.findtext("{*}properties/{*}auth.output"))
        self.assertIn("-Pauth-lite", (ROOT / ".github/workflows/ci.yml").read_text())

    def test_both_jobs_require_each_session_test(self):
        workflow = (ROOT / ".github/workflows/ci.yml").read_text()
        full, lite = workflow.split("  auth-production:", 1)
        for backend in ("satoken", "shiro"):
            for method in ("loginShouldRestoreOnlyItsOwnSessionAndLogoutShouldRevokeToken",
                           "interleavedSessionsAndExceptionalRequestShouldRemainIsolated"):
                check = f"--require-test io.ddd4j.quarkus.sample.auth.{backend}.AuthJourneyTest#{method}"
                self.assertIn(check, full)
                self.assertIn(check, lite)
            self.assertIn(PREFIX + backend + "/target/auth-lite/surefire-reports", lite)

    def test_layered_and_messaging_packages_are_independent(self):
        modules = ET.parse(SAMPLES / "pom.xml").findall("{*}modules/{*}module")
        self.assertEqual(26, len(modules))
        for name in ("jwt", "layered", "mq-disruptor", "mq-kafka", "mq-rabbitmq"):
            with self.subTest(name=name):
                pom = ET.parse(SAMPLES / (PREFIX + name) / "pom.xml")
                self.assertEqual("false", pom.findtext("{*}properties/{*}quarkus.build.skip"))
                self.assertTrue(any(p.findtext("{*}artifactId") == "quarkus-maven-plugin"
                                    and "build" in [g.text for g in p.findall(".//{*}goal")]
                                    for p in pom.findall("{*}build/{*}plugins/{*}plugin")))
        self.assertIn("verify-order-runners.py", (ROOT / ".github/workflows/ci.yml").read_text())


class SampleModuleGateTest(unittest.TestCase):
    def setUp(self):
        spec = importlib.util.spec_from_file_location("standards", ROOT / "scripts/verify-project-standards.py")
        self.gate = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(self.gate)
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.gate.ROOT = Path(temp.name)
        self.samples = self.gate.ROOT / SAMPLES.name
        for source in [SAMPLES / "pom.xml", *SAMPLES.glob(PREFIX + "*/pom.xml")]:
            dest = self.samples / source.relative_to(SAMPLES)
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(source.read_bytes())
        self.gate.verify_sample_modules()

    def test_extra_or_duplicate_module_rejected(self):
        pom = self.samples / "pom.xml"
        original = pom.read_text()
        for extra in ("jwt", "unexpected"):
            with self.subTest(extra=extra):
                pom.write_text(original.replace("</modules>", f"<module>{PREFIX}{extra}</module></modules>"))
                with self.assertRaises(SystemExit):
                    self.gate.verify_sample_modules()

    def test_jwt_must_be_an_independent_application(self):
        pom = self.samples / (PREFIX + "jwt") / "pom.xml"
        pom.write_text(pom.read_text().replace("quarkus-maven-plugin", "other-plugin"))
        with self.assertRaises(SystemExit):
            self.gate.verify_sample_modules()

    def test_external_sample_dependency_in_profile_is_rejected(self):
        pom = self.samples / (PREFIX + "satoken") / "pom.xml"
        pom.write_text(pom.read_text().replace("</profile>", """
            <dependencies><dependency><groupId>io.ddd4j</groupId>
            <artifactId>ddd4j-sample-domain</artifactId></dependency></dependencies></profile>""", 1))
        with self.assertRaises(SystemExit):
            self.gate.verify_sample_modules()
