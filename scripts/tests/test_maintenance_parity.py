import sys
import unittest
import zipfile
from pathlib import Path
from tempfile import TemporaryDirectory

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import maintenance_parity as parity


class MaintenanceParityTest(unittest.TestCase):
    def test_weekly_checker_and_its_tests_are_shared(self):
        shared = {row.split(":", 1)[0] for row in parity.snapshot(parity.ROOT)["shared"]}
        for name in ("check_dependencies.py", "tests/test_candidate.py",
                     "tests/test_check_dependencies.py", "tests/test_uniform_contract.py"):
            self.assertIn("scripts/dependencies/" + name, shared)

    def test_rejects_one_sided_changes(self):
        for category in ("modules", "routes", "tests", "brokers", "images", "dependencies"):
            with self.subTest(category=category), self.assertRaisesRegex(ValueError, category):
                parity.compare({category: ["item"]}, {category: []})

    def test_current_gate_and_actual_contract_are_required(self):
        workflow = parity.ROOT / ".github/workflows"
        self.assertIn("scripts/maintenance_parity.py --packages", (workflow / "ci.yml").read_text())
        self.assertIn("scripts/maintenance_parity.py", (workflow / "security.yml").read_text())
        self.assertIn("scripts/maintenance_parity.py --peer", (workflow / "maintenance-parity.yml").read_text())
        snapshot = parity.snapshot(parity.ROOT)
        self.assertIn("mysql.version=26.10.0", snapshot["dependencies"])
        self.assertGreater(len(snapshot["api"]), 0)
        self.assertTrue(any("exchangeOutboxAndReplayHistory" in item for item in snapshot["required"]))

    def test_rejects_missing_or_extra_runtime_libraries(self):
        with TemporaryDirectory() as temp:
            root = Path(temp)
            with self.assertRaises(ValueError):
                parity.inspect_package(root, "jpa")
            lib = root / "lib/main"
            lib.mkdir(parents=True)
            (root / "quarkus-run.jar").touch()
            with self.assertRaisesRegex(ValueError, "Connector/J"):
                parity.inspect_package(root, "jpa")
            def add(name, entry="sample/Entry.class"):
                with zipfile.ZipFile(lib / name, "w") as jar:
                    jar.writestr(entry, b"demo")

            add("com.mysql.mysql-connector-j-26.10.0.jar", "com/mysql/cj/jdbc/Driver.class")
            parity.inspect_package(root, "jpa")
            with self.assertRaisesRegex(ValueError, "Connector/J"):
                parity.inspect_package(root, "r2dbc")
            native = "io.netty.netty-resolver-dns-native-macos-"
            add(native + "4.1.140.Final-osx-aarch_64.jar")
            add(native + "4.1.140.Final-osx-x86_64.jar")
            parity.inspect_package(root, "jpa")
            add("org.sample.util-1.0.jar")
            for name, entry in [
                (native + "4.1.141.Final-osx-x86_64.jar", "duplicate.class"),
                ("org.sample.util-2.0.jar", "util.class"),
                ("old-driver.jar", "com/mysql/cj/jdbc/Driver.class"),
                ("bad.jar", "org/springframework/core/ClassUtils.class"),
                ("test.jar", "org/junit/Test.class"),
                ("leak.jar", "org/testcontainers/DockerClientFactory.class"),
                ("io.micrometer.micrometer-observation-1.1.jar", "sample.class"),
            ]:
                if "micrometer" in name:
                    add("io.micrometer.micrometer-core-1.0.jar")
                add(name, entry)
                with self.subTest(name=name), self.assertRaises(ValueError):
                    parity.inspect_package(root, "jpa")
                (lib / name).unlink()
