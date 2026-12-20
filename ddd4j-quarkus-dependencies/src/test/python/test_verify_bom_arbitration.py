import os
import unittest
from unittest.mock import call, patch
import xml.etree.ElementTree as ET

import verify_bom_arbitration as gate


class ProjectIndexTest(unittest.TestCase):

    def test_ci_maven_calls_use_the_job_scoped_repository_and_refresh_snapshots(self):
        previous = os.environ.get("DDD4J_QUARKUS_CI_REPO")
        try:
            os.environ["DDD4J_QUARKUS_CI_REPO"] = "/tmp/ddd4j-quarkus-ci"
            self.assertEqual(
                ["-U", "-Dmaven.repo.local=/tmp/ddd4j-quarkus-ci"],
                gate.maven_args(gate.Path(".")),
            )
        finally:
            if previous is None:
                os.environ.pop("DDD4J_QUARKUS_CI_REPO", None)
            else:
                os.environ["DDD4J_QUARKUS_CI_REPO"] = previous

    def test_cache_discovery_does_not_require_a_published_reactor_bom(self):
        root = gate.Path("/repository")
        with patch.object(gate, "run_maven") as run:
            run.return_value.stdout = "/isolated-cache"
            self.assertEqual(gate.Path("/isolated-cache"), gate.local_repository(root, []))
            run.assert_called_once_with(root, [], "-q", "-N", "-f", str(root / "pom.xml"),
                                        "help:evaluate", "-Dexpression=settings.localRepository", "-DforceStdout")

    def test_cache_path_preserves_spaces_and_ignores_maven_log_prefix(self):
        with patch.object(gate, "run_maven") as run:
            run.return_value.stdout = "[INFO] [stdout] /isolated cache/repository\n"
            self.assertEqual(gate.Path("/isolated cache/repository"), gate.local_repository(gate.Path("/repo"), []))

    def test_fetches_both_official_poms_without_transitive_dependencies(self):
        root = gate.Path("/repository")
        args = ["-U", "-Dmaven.repo.local=/isolated-cache"]
        with patch.object(gate, "run_maven") as run:
            gate.resolve_boms(root, args)
            self.assertEqual([
                call(root, args, "-q", "-N", "org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get",
                     f"-Dartifact=io.quarkus.platform:quarkus-bom:{version}:pom", "-Dtransitive=false")
                for version in (gate.PLATFORM, gate.REFERENCE)
            ], run.call_args_list)

    def test_inherits_group_id_and_rejects_duplicate_coordinates(self):
        projects = [
            ET.fromstring("<project><parent><groupId>io.ddd4j.quarkus</groupId></parent><artifactId>duplicate</artifactId></project>"),
            ET.fromstring("<project><groupId>io.ddd4j.quarkus</groupId><artifactId>duplicate</artifactId></project>"),
        ]
        with self.assertRaisesRegex(ValueError, "Duplicate reactor project coordinate"):
            gate.index_projects(projects)


class ConnectorTest(unittest.TestCase):
    driver = ("com.mysql", "mysql-connector-j", "jar", "")
    other = ("io.vertx", "vertx-core", "jar", "")

    def test_only_connector_changes_and_baseline_is_immutable(self):
        base = {self.driver: "26.7.0", self.other: "4.5.36"}
        actual = gate.build_platform(base, {self.driver: "26.10.0", self.other: "5.2.3"})
        self.assertEqual({self.driver: "26.10.0", self.other: "4.5.36"}, actual)
        self.assertEqual("26.7.0", base[self.driver])

    def test_missing_or_drifted_official_version_fails_closed(self):
        for old, new in [(None, "26.10.0"), ("9.7.0", "26.10.0"), ("26.7.0", None),
                         ("26.7.0", "26.7.0"), ("26.7.0", "27.1.0")]:
            with self.assertRaises(ValueError):
                gate.build_platform({self.driver: old}, {self.driver: new})

    def test_reject_changes_in_direct_or_managed_dependencies(self):
        expected = {self.driver: "26.10.0", self.other: "4.5.36"}
        self.assertFalse(gate.mismatches(expected, expected, {}))
        for key, version in [(self.driver, "26.7.0"), (self.driver, "26.11.0"), (self.other, "5.2.3")]:
            self.assertTrue(gate.mismatches(expected, {**expected, key: version}, {}))
            self.assertTrue(gate.mismatches(expected, expected, {key: version}))
        self.assertTrue(gate.mismatches(expected, {self.other: "4.5.36"}, {}))


if __name__ == "__main__":
    unittest.main()
