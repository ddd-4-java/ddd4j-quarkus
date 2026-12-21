import re
import unittest
from pathlib import Path


WORKFLOW = Path(__file__).parents[2] / ".github" / "workflows" / "ci.yml"


class CiTestGatesTest(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.workflow = WORKFLOW.read_text(encoding="utf-8")

    def test_every_maven_test_command_explicitly_enables_tests(self):
        commands = re.findall(r"(?ms)^\s*run:\s*(?:\|\s*)?(.*?)(?=^\s*- name:|^\s*- uses:|^\s{2}\w|\Z)", self.workflow)
        maven_commands = [command for command in commands if "./mvnw" in command]
        self.assertTrue(maven_commands)
        for command in maven_commands:
            self.assertIn("-DskipTests=false", command, command)

    def test_test_report_upload_fails_when_reports_are_missing(self):
        self.assertIn("if-no-files-found: error", self.workflow)

    def test_all_test_jobs_verify_non_empty_reports(self):
        self.assertEqual(3, self.workflow.count("scripts/verify-test-reports.py"))

    def test_reactor_requires_previous_skips_and_native_dns(self):
        self.assertEqual(3, self.workflow.count("scripts/verify-test-reports.py --reject-skipped"))
        reactor = self.workflow.split("  auth-production:", 1)[0]
        for method in (
            "auth.jwt.JwtSubjectProviderQuarkusTest#requestScopedJwtSubjectInjectedWithPrincipalFromTokenAndHeaders",
            "auth.jwt.JwtSubjectProviderQuarkusTest#rejectsUntrustedHeadersAndInvalidTokens",
            "auth.jwt.JwtSubjectTest#rejectsInvalidTokens",
            "sample.jwt.JwtJourneyTest#verifiesIdentityAndRevocation",
            "sample.jwt.JwtJourneyTest#tradesWithRoleOwnerAndTenantChecks",
            "mq.mqttmica.MicaMqttQuarkusIntegrationTest#shouldPublishAndConsumeOrderCreatedEventEndToEnd",
            "mq.mqttmica.MicaMqttContainerClientIntegrationTest#shouldPublishAndConsumeEventThroughRealMicaMqttContainer",
            "mq.ons.OnsQuarkusIntegrationTest#shouldInjectMQClient",
            "mq.ons.OnsQuarkusIntegrationTest#shouldPublishAndConsumeOrderCreatedEventEndToEnd",
            "sample.NettyMacDnsTest#bothMacArchitecturesAreAvailableAndMacUsesNativeDns",
        ):
            self.assertIn("--require-test io.ddd4j.quarkus." + method, reactor)
        self.assertIn("required_test: io.ddd4j.quarkus.mq.ons.OnsQuarkusIntegrationTest#shouldPublishAndConsumeOrderCreatedEventEndToEnd", self.workflow)

    def test_ci_runs_gate_self_tests_and_domain_contracts(self):
        lint, verify = self.workflow.split("  unit-and-contract:", 1)
        for directory in ("scripts", "scripts/tests"):
            self.assertIn(f"python3 -B -m unittest discover -s {directory} -p 'test_*.py'", lint)
        self.assertIn("python3 -B scripts/check_no_records.py", lint)
        reactor = verify.split("  auth-production:", 1)[0]
        self.assertIn("python3 scripts/verify-project-standards.py --reports", reactor)
        self.assertIn("python3 -B scripts/verify-jwt-runner.py", reactor)

    def test_full_and_auth_lite_require_all_redis_scenarios(self):
        full, lite = self.workflow.split("  auth-production:", 1)
        lite = lite.split("  broker-integration:", 1)[0]
        for job in (full, lite):
            for method in (
                "rejectsMissingAndMalformedCredentials", "logsInAuthorizesRenewsAndRevokesUsingRedis",
                "rejectsForgedScopeHeadersAndRevokedTokens", "auditContainsOnlyTrustedIdentityAndRequestOutcome",
                "verifiedDataScopeKeepsSharedAccountSessionsIsolated",
            ):
                self.assertIn(f"--require-test io.ddd4j.quarkus.auth.satoken.SaTokenHttpRedisTest#{method}", job)
        self.assertIn("ddd4j-quarkus-auth/ddd4j-quarkus-auth-satoken/target/surefire-reports", lite)

    def test_full_reactor_log_rejects_unrecognized_quarkus_configuration(self):
        self.assertIn("tee quarkus-verify.log", self.workflow)
        self.assertIn(
            "python3 scripts/verify-quarkus-log.py --reject-settings-problems quarkus-verify.log",
            self.workflow,
        )

    def test_maven_jobs_check_both_output_streams_for_startup_warnings(self):
        for log in ("quarkus-verify.log", "auth-package.log", "broker-verify.log"):
            self.assertIn(f"2>&1 | tee {log}", self.workflow)
            self.assertIn(f"verify-quarkus-log.py --reject-settings-problems {log}", self.workflow)

    def test_every_ci_maven_command_uses_maven3_entrypoint(self):
        commands = re.findall(r"(?ms)^\s*run:\s*(?:\|\s*)?(.*?)(?=^\s*- name:|^\s*- uses:|^\s{2}\w|\Z)", self.workflow)
        maven_commands = [command for command in commands if "mvnw" in command]
        self.assertTrue(maven_commands)
        for command in maven_commands:
            self.assertIn("./mvnw ", command, command)
            self.assertNotIn("./mvnw-quarkus", command, command)

    def test_java17_and_21_verify_full_and_lightweight_apps(self):
        full, lite = self.workflow.split("  auth-production:", 1)
        lite, broker = lite.split("  broker-integration:", 1)
        for job in (full, lite):
            self.assertIn("java: [ '17', '21' ]", job)
            self.assertIn("DDD4J_UPSTREAM_JAVA_HOME=$JAVA_HOME", job)
        self.assertIn("-Pauth-lite -Dddd4j.auth.lite=true", lite)
        self.assertIn("-Pintegration", broker)

    def test_every_broker_declares_and_requires_its_integration_class(self):
        self.assertEqual(13, len(re.findall(r"^\s+test_class:", self.workflow, re.MULTILINE)))
        self.assertEqual(13, len(re.findall(r"^\s+required_test:", self.workflow, re.MULTILINE)))
        self.assertIn('--require-class "${{ matrix.test_class }}"', self.workflow)
        self.assertIn('--require-test "${{ matrix.required_test }}"', self.workflow)

    def test_reactor_requires_backported_database_broker_and_cleanup_tests(self):
        reactor = self.workflow.split("  auth-production:", 1)[0]
        for method in (
            "data.jpa.PostgresHibernateContainerIntegrationTest#shouldDiscardEntityRolledBackInTransaction",
            "data.jpa.PostgresJdbcContainerSmokeTest#jdbcRoundTripAgainstContainer",
            "data.jpa.PostgresContainerCrudSmokeTest#shouldCreateTableAndCrudRoundTrip",
            "mq.testcontainers.MqttPersistenceLifecycleTest#shouldRestoreDirectoryWhenPropertiesFail",
            "mq.testcontainers.SqsQuarkusTestResourceContractTest#shouldRestartCleanlyAfterStopWithUnstartedStopBeingIdempotent",
            "auth.license.LicenseEnabledEndToEndQuarkusTest#failedFixturePreparationDeletesTemporaryKeyMaterial",
            "web.Ddd4jQuarkusWebConsumerTest#shouldClearRequestContextOnTheResourceServiceThreadAfterResponse",
        ):
            self.assertIn("--require-test io.ddd4j.quarkus." + method, reactor)
        self.assertEqual(10, len(re.findall(r"--require-test \S+ContainerClientIntegrationTest#", reactor)))

    def test_every_required_broker_method_exists_in_source(self):
        repo = WORKFLOW.parents[2]
        required_tests = re.findall(r"^\s+required_test:\s+(\S+)$", self.workflow, re.MULTILINE)
        required_tests.extend(re.findall(r"--require-test (io\.ddd4j\.\S+)", self.workflow))
        java_sources = {}
        for source in repo.glob("ddd4j-quarkus-*/**/src/*test/java/**/*.java"):
            class_name = source.relative_to(repo).as_posix().split("/java/", 1)[1][:-5].replace("/", ".")
            java_sources.setdefault(class_name, []).append(source)
        for required_test in required_tests:
            class_name, method_name = required_test.rsplit("#", 1)
            sources = java_sources.get(class_name, [])
            self.assertEqual(1, len(sources), required_test)
            source_text = sources[0].read_text(encoding="utf-8")
            if method_name.endswith(r"\(Path\)"):
                method_name = method_name[:-len(r"\(Path\)")]
                self.assertIn(f"void {method_name}(@TempDir Path ", source_text, required_test)
            self.assertIn(f"void {method_name}(", source_text, required_test)


if __name__ == "__main__":
    unittest.main()
