import os
import subprocess
import tempfile
import unittest
from pathlib import Path


WRAPPER = Path(__file__).parents[2] / "mvnw"


class MavenWrapperDownloadResilienceTest(unittest.TestCase):

    def test_distribution_download_retries_transient_network_failures(self):
        wrapper = WRAPPER.read_text(encoding="utf-8")
        self.assertIn("wget --tries=3 --timeout=30", wrapper)
        self.assertIn("curl --retry 3 --retry-all-errors --connect-timeout 30", wrapper)

    def test_distribution_has_a_pinned_digest(self):
        properties = WRAPPER.parent / ".mvn/wrapper/maven-wrapper.properties"
        self.assertRegex(properties.read_text(), r"(?m)^distributionSha256Sum=[a-f0-9]{64}$")

    def test_archive_retry_requires_central_and_keeps_digest_verification(self):
        properties = WRAPPER.parent / ".mvn/wrapper/maven-wrapper.properties"
        central = next(line.split("=", 1)[1] for line in properties.read_text().splitlines()
                       if line.startswith("distributionUrl="))
        version, name = central.split("/")[-2:]
        archive = f"https://archive.apache.org/dist/maven/maven-{version[0]}/{version}/binaries/{name}"
        for custom in (False, True):
            with self.subTest(custom=custom), tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                curl = root / "curl"
                curl.write_text("""#!/bin/sh
while [ "$1" != -o ]; do shift; done
echo "$3" >> "$HOME/requests"
case "$3" in
  https://archive.apache.org/*) printf corrupt > "$2" ;;
  *) exit 22 ;;
esac
""")
                curl.chmod(0o700)
                env = {"PATH": directory + os.pathsep + os.environ["PATH"], "HOME": directory,
                       "MAVEN_USER_HOME": directory, "LC_ALL": "C"}
                if custom:
                    env["MVNW_REPOURL"] = "https://mirror.example.invalid"
                result = subprocess.run([str(WRAPPER), "-v"], env=env, cwd=WRAPPER.parent,
                                        capture_output=True, text=True, timeout=20)
                requests = (root / "requests").read_text().splitlines()
                self.assertNotEqual(0, result.returncode)
                if custom:
                    self.assertEqual(1, len(requests))
                    self.assertTrue(requests[0].startswith(env["MVNW_REPOURL"] + "/"))
                else:
                    self.assertEqual([central, archive], requests)
                    self.assertIn("Failed to validate Maven distribution SHA-256", result.stderr)
                self.assertFalse(list(root.glob("wrapper/dists/**/bin/mvn")))

    def test_broken_download_never_reaches_extraction(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            # Simulate a transient-error-prone wget and a corrupt proxy response from curl.
            curl = root / "curl"
            curl.write_text('#!/bin/sh\nwhile [ "$1" != -o ]; do shift; done\nprintf corrupt > "$2"\n')
            wget = root / "wget"
            wget.write_text("#!/bin/sh\nexit 8\n")
            for command in (wget, curl):
                command.chmod(0o700)
            env = {"PATH": directory + os.pathsep + os.environ["PATH"], "HOME": directory,
                   "MAVEN_USER_HOME": directory, "LC_ALL": "C"}
            result = subprocess.run([str(WRAPPER), "-v"], env=env, cwd=WRAPPER.parent,
                                    capture_output=True, text=True, timeout=20)
            self.assertNotEqual(0, result.returncode)
            self.assertIn("Failed to validate Maven distribution SHA-256", result.stderr)
            self.assertFalse(list(root.glob("wrapper/dists/**/bin/mvn")))


if __name__ == "__main__":
    unittest.main()
