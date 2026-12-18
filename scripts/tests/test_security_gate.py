import json
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class SecurityGateTest(unittest.TestCase):
    def test_contract(self):
        subprocess.run(["ruby", "scripts/verify-security-workflow.rb"], cwd=ROOT, check=True)
        workflow = (ROOT / ".github/workflows/security.yml").read_text()
        if (ROOT / "pom.xml").exists():
            self.assertEqual(1, workflow.count("secrets.NVD_API_KEY"))
            self.assertIn("environment: ddd4j-security-scan", workflow)
            self.assertIn("concurrency: ddd4j-nvd-refresh-${{ github.ref_name }}", workflow)
            self.assertIn("wait-for-processing: true", workflow)
        else:
            self.assertNotIn("secrets.", workflow)
            self.assertIn("workflow_dispatch", workflow)

    def test_fail_closed(self):
        if not (ROOT / "pom.xml").exists():
            self.assertIn("expected_sha", (ROOT / ".github/workflows/security.yml").read_text())
            return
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
