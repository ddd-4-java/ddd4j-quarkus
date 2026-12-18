import re
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path


REPOSITORY = Path(__file__).parents[2]


class QuarkusMavenCiEntrypointTest(unittest.TestCase):

    def test_workflows_and_composite_actions_do_not_bypass_quarkus_entrypoint(self):
        files = sorted((REPOSITORY / ".github").rglob("*.yml"))
        files += sorted((REPOSITORY / ".github").rglob("*.yaml"))
        bypasses = []
        bridge_uses = []
        for path in files:
            for line_number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
                if re.search(r"(?:^|\s)\./mvnw(?:\s|$)", line):
                    bypasses.append(f"{path.relative_to(REPOSITORY)}:{line_number}")
                if "./mvnw-quarkus" in line:
                    bridge_uses.append(f"{path.relative_to(REPOSITORY)}:{line_number}")
        self.assertEqual([], bypasses, "direct Maven wrapper calls: " + ", ".join(bypasses))
        self.assertTrue(bridge_uses, "no workflow or composite action uses mvnw-quarkus")

    def test_security_contract_checks_each_goal_and_the_actual_wrapper(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            validator = "scripts/verify-security-workflow.rb"
            action = ".github/actions/security-scan/action.yml"
            configure = ".github/actions/configure-maven/action.yml"
            for name in (validator, action, configure, ".github/workflows/security.yml", "pom.xml",
                         "mvnw-quarkus", ".mvn/maven3-home/conf/settings.xml"):
                (root / name).parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(REPOSITORY / name, root / name)

            def check():
                return subprocess.run(["ruby", validator], cwd=root, capture_output=True, text=True)

            result = check()
            self.assertEqual(0, result.returncode, result.stderr)
            bootstrap = (root / configure).read_text()
            (root / configure).write_text(bootstrap.replace('          exit 0', '          if true; then', 1))
            self.assertNotEqual(0, check().returncode)
            (root / configure).write_text(bootstrap)
            original = (root / action).read_text()
            calls = list(re.finditer(r"\./mvnw-quarkus\b", original))
            self.assertEqual(5, len(calls))
            for call in calls:
                with self.subTest(offset=call.start()):
                    (root / action).write_text(original[:call.start()] + "./mvnw" + original[call.end():])
                    self.assertNotEqual(0, check().returncode)
            (root / action).write_text(original)
            wrapper = (root / "mvnw-quarkus").read_text()
            for option in ("-Dddd4j.maven.home", "--install-settings"):
                with self.subTest(option=option):
                    (root / "mvnw-quarkus").write_text(wrapper.replace(option, "--missing"))
                    self.assertNotEqual(0, check().returncode)


if __name__ == "__main__":
    unittest.main()
