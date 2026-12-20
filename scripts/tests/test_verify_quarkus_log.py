import subprocess
import tempfile
import unittest
from pathlib import Path


SCRIPT = Path(__file__).parents[1] / "verify-quarkus-log.py"


class VerifyQuarkusLogTest(unittest.TestCase):

    def run_verifier(self, content: str, *args: str) -> subprocess.CompletedProcess[str]:
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory) / "verify.log"
            log.write_text(content, encoding="utf-8")
            return subprocess.run(
                ["python3", str(SCRIPT), *args, str(log)],
                text=True,
                capture_output=True,
                check=False,
            )

    def test_rejects_unrecognized_quarkus_configuration(self):
        result = self.run_verifier(
            'WARN Unrecognized configuration key "quarkus.hibernate-orm.enabled" was provided\n'
        )
        self.assertNotEqual(0, result.returncode)
        self.assertIn("unrecognized Quarkus configuration", result.stderr)

    def test_rejects_deprecated_quarkus_configuration(self):
        result = self.run_verifier(
            'WARN The "quarkus.hibernate-orm.database.generation" config property is deprecated '
            'and should not be used anymore.\n'
        )
        self.assertNotEqual(0, result.returncode)
        self.assertIn("deprecated Quarkus configuration", result.stderr)

    def test_rejects_lost_redis_consumer_connection(self):
        result = self.run_verifier(
            "ERROR [### DDD4J-MQ : redisStreamMQClient ###] Consume MQ failed!: "
            "redis.clients.jedis.exceptions.JedisConnectionException: Unexpected end of stream.\n"
        )
        self.assertNotEqual(0, result.returncode)
        self.assertIn("Redis Stream consumer failed", result.stderr)

    def test_rejects_interrupted_sqs_ack_after_successful_listener(self):
        result = self.run_verifier(
            "ERROR Consume MQ failed: java.lang.IllegalStateException: SQS ack operation failed, id=private-id\n"
            "[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0\n[INFO] BUILD SUCCESS\n"
        )
        self.assertNotEqual(0, result.returncode)
        self.assertIn("SQS acknowledgment failed", result.stderr)
        self.assertNotIn("private-id", result.stderr)

    def test_rejects_failed_after_completion_even_when_tests_pass(self):
        result = self.run_verifier("WARN ARJUNA012129: TwoPhaseCoordinator.afterCompletion - failed\n")
        self.assertNotEqual(0, result.returncode)
        self.assertIn("transaction callback", result.stderr)

    def test_rejects_deprecated_maven_installation_settings_option(self):
        result = self.run_verifier(
            "[WARNING] The option -gs,--global-settings is deprecated and will be removed "
            "in a future version since Maven 4.0.0\n[INFO] BUILD SUCCESS\n"
        )
        self.assertNotEqual(0, result.returncode)
        self.assertIn("deprecated Maven settings option", result.stderr)

    def test_rejects_unknown_testcontainers_modules_even_on_success(self):
        for module in ("org.testcontainers", "org.testcontainers.pulsar"):
            with self.subTest(module=module):
                result = self.run_verifier(
                    f"[WARNING] [stderr] WARNING: Unknown module: {module} specified to --add-opens\n"
                    "[INFO] BUILD SUCCESS\n"
                )
                self.assertNotEqual(0, result.returncode)
                self.assertIn("unknown module", result.stderr)

    def test_accepts_clean_log(self):
        result = self.run_verifier("[INFO] BUILD SUCCESS\n")
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("Quarkus log verified", result.stdout)

    def test_rejects_jsqlparser_instrumentation_failure_even_on_build_success(self):
        result = self.run_verifier(
            "[WARNING] [stderr] java.io.IOException: Error while instrumenting "
            "net/sf/jsqlparser/parser/CCJSqlParserTokenManager with JaCoCo\n[INFO] BUILD SUCCESS\n"
        )
        self.assertNotEqual(0, result.returncode)
        self.assertIn("JaCoCo instrumentation", result.stderr)

    def test_rejects_netty_native_dns_load_failure(self):
        result = self.run_verifier(
            "[INFO] [stdout] ERROR Unable to load io.netty.resolver.dns.macos."
            "MacOSDnsServerAddressStreamProvider, fallback to system defaults.\n"
        )
        self.assertNotEqual(0, result.returncode)
        self.assertIn("Netty macOS DNS", result.stderr)

    def test_rejects_empty_log(self):
        result = self.run_verifier("  \n")
        self.assertNotEqual(0, result.returncode)
        self.assertIn("empty build log", result.stderr)

    def test_diagnostics_identify_the_line_without_reprinting_configuration_values(self):
        for warning in ("Unrecognized configuration key", "config property is deprecated",
                        "Settings problem encountered"):
            with self.subTest(warning=warning):
                result = self.run_verifier(f"Starting\nWARN {warning} SAMPLE_PRIVATE_VALUE\n",
                                           "--reject-settings-problems")
                self.assertNotEqual(0, result.returncode)
                self.assertIn("verify.log:2:", result.stderr)
                self.assertNotIn("SAMPLE_PRIVATE_VALUE", result.stderr + result.stdout)

    def test_accepts_clean_log(self):
        result = self.run_verifier("[INFO] BUILD SUCCESS\n", "--reject-settings-problems")
        self.assertEqual(0, result.returncode, result.stderr)

    def test_optionally_rejects_maven_settings_reader_problems(self):
        result = self.run_verifier(
            "WARN Settings problem encountered at apache-maven/conf/settings.xml\n",
            "--reject-settings-problems",
        )
        self.assertNotEqual(0, result.returncode)
        self.assertIn("Maven settings reader problem", result.stderr)


if __name__ == "__main__":
    unittest.main()
