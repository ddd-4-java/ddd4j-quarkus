import json
import os
import subprocess
import tempfile
import textwrap
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class SecurityGateTest(unittest.TestCase):
    def test_contract(self):
        subprocess.run(["ruby", "scripts/verify-security-workflow.rb"], cwd=ROOT, check=True)
        workflow = (ROOT / ".github/workflows/security.yml").read_text()
        self.assertTrue((ROOT / "pom.xml").exists())
        self.assertEqual(1, workflow.count("secrets.NVD_API_KEY"))
        self.assertIn("environment: ddd4j-security-scan", workflow)
        self.assertIn("concurrency: ddd4j-nvd-refresh-${{ github.ref_name }}", workflow)
        self.assertIn("wait-for-processing: true", workflow)

    def test_master_controller_has_no_scan_credentials_or_checkout(self):
        workflow = (ROOT / ".github/workflows/security.yml").read_text()
        controller = workflow.split("  dispatch:\n", 1)[1].split("  authorize:\n", 1)[0]
        for word in ("secrets.", "environment:", "checkout", "MAVEN_SETTINGS_XML", "NVD_API_KEY"):
            self.assertNotIn(word, controller)
        for word in ("workflow_dispatch", "refs/heads/master", "expected_sha", "feature/3.3.x, feature/4.0.x",
                     "security-manifest.json", "Forbidden Spring component", ".tree.sha", "GITHUB_SHA"):
            self.assertIn(word, controller)

    def test_pinned_master_refuses_a_different_commit_or_tree_before_dispatch(self):
        workflow = (ROOT / ".github/workflows/security.yml").read_text()
        controller = workflow.split("  dispatch:\n", 1)[1].split("  authorize:\n", 1)[0]
        command = textwrap.dedent(controller.split("run: |\n", 1)[1])
        with tempfile.TemporaryDirectory() as tmp:
            stub = Path(tmp) / "gh"
            stub.write_text("""#!/bin/bash
case "$2" in
  */branches/*) echo '{"protected":true,"commit":{"sha":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}}' ;;
  */git/commits/*) echo "${2##*/}" ;;
  *) touch called; exit 1 ;;
esac
""")
            stub.chmod(0o700)
            for expected in ("a" * 40, "c" * 40):
                env = dict(PATH=tmp + os.pathsep + os.environ["PATH"], TARGET="feature/4.0.x",
                           GITHUB_REPOSITORY="test/repo", GITHUB_SHA="a" * 40, EXPECTED=expected,
                           GITHUB_STEP_SUMMARY=str(Path(tmp) / "summary"))
                result = subprocess.run(["bash", "-c", command], cwd=tmp, env=env, capture_output=True)
                self.assertEqual(1, result.returncode, result.stderr)
                self.assertFalse((Path(tmp) / "called").exists())

    def test_policy_keeps_the_platform_and_driver_locked_on_all_three_branches(self):
        policy = json.loads((ROOT / ".github/dependency-policy.json").read_text())
        for ref in ("master", "feature/3.3.x", "feature/4.0.x"):
            fixed = policy["branches"][ref]["fixed_properties"]
            self.assertEqual("3.40.2.1", fixed["quarkus-bom.version"])
            self.assertEqual("26.10.0", fixed["mysql.version"])

    def test_fail_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            base = Path(directory)
            def check():
                return subprocess.run(["python3", str(ROOT / "scripts/verify-security-reports.py")],
                                      cwd=base, env=dict(os.environ, GITHUB_SHA="a"*40),
                                      capture_output=True).returncode
            self.assertNotEqual(0, check())
            purl = "pkg:maven/example/a@1?type=jar"
            (base / "target").mkdir()
            (base / "target/security-inputs.json").write_text(json.dumps({purl: {"type": "jar", "sha256": "a"*64}}))
            prefix = "target/dependency-check/dependency-check-report."
            files = {prefix+"html": "<html>Dependency-Check</html>",
                     prefix+"json": json.dumps({"dependencies": [{"fileName": "a.jar", "sha256": "a"*64}]}),
                     prefix+"sarif": json.dumps({"version": "2.1.0", "runs": [
                         {"tool": {"driver": {"name": "Dependency-Check"}}, "results": []}]})}
            for scope in ("runtime", "build-test"):
                path = "target/sbom/" + scope + "/bom."
                files[path+"json"] = json.dumps({"bomFormat": "CycloneDX", "components": [{"name": "a", "purl": purl}]})
                files[path+"xml"] = "<bom><components><component/></components></bom>"
            for stage in ("odc-raw", "odc-intermediate"):
                files[f"target/{stage}/dependency-check-report.json"] = files[prefix + "json"]
            for name, data in files.items():
                (base / name).parent.mkdir(parents=True, exist_ok=True)
                (base / name).write_text(data)
            self.assertEqual(0, check())
            for name, data in files.items():
                (base / name).write_text("")
                self.assertNotEqual(0, check(), name)
                (base / name).write_text(data)
            for invalid in ('{"dependencies":[]}', '{"dependencies":[{}],"url":"https://user:pass@example.org"}'):
                (base / (prefix+"json")).write_text(invalid)
                self.assertNotEqual(0, check())

    def test_public_build_is_isolated_from_protected_maven_settings(self):
        action = (ROOT / ".github/actions/configure-maven/action.yml").read_text()
        self.assertIn('test -z "$MAVEN_SETTINGS_XML"', action)
        self.assertIn('GITHUB_EVENT_NAME" == pull_request', action)
        self.assertIn('GITHUB_REF_PROTECTED" != true', action)
        self.assertIn('GITHUB_REF" != refs/heads/feature/4.0.x', action)
        self.assertIn('bash scripts/install-public-snapshots.sh', action)
        self.assertIn('dependency:go-offline', action)
        script = (ROOT / "scripts/install-public-snapshots.sh").read_text()
        self.assertIn('git get-tar-commit-id', script)
        self.assertNotIn("secrets.", script)
        self.assertNotIn("settings.xml.XXXXXX", script)
        self.assertNotIn("NVD_API_KEY", script)
        self.assertNotIn("enforcer.skip", script)
