import os
import unittest
from unittest.mock import patch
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

    def test_inherits_group_id_and_rejects_duplicate_coordinates(self):
        projects = [
            ET.fromstring("<project><parent><groupId>io.ddd4j.quarkus</groupId></parent><artifactId>duplicate</artifactId></project>"),
            ET.fromstring("<project><groupId>io.ddd4j.quarkus</groupId><artifactId>duplicate</artifactId></project>"),
        ]
        with self.assertRaisesRegex(ValueError, "Duplicate reactor project coordinate"):
            gate.index_projects(projects)


if __name__ == "__main__":
    unittest.main()
