import hashlib
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import os
import sys
from unittest.mock import patch
import unittest

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / 'scripts/dependencies'))
import check_dependencies as checker
import weekly_quarkus as weekly


class WeeklyQuarkusTests(unittest.TestCase):
    def test_current_database_only(self):
        with TemporaryDirectory() as d:
            folder = Path(d)
            db = folder / 'odc.mv.db'
            db.write_bytes(b'current')
            digest = hashlib.sha256(db.read_bytes()).hexdigest()
            with patch.dict(os.environ, TARGET_SHA='a' * 40, GITHUB_RUN_ID='777',
                            GITHUB_RUN_ATTEMPT='2', WEEKLY_ODC_DIGEST=digest):
                weekly.record_refresh(folder, folder)
                self.assertEqual(json.loads((folder / 'refresh.json').read_bytes()),
                                 dict(sha='a' * 40, run='777', attempt='2', digest=digest))
                db.write_bytes(b'wrong')
                with self.assertRaises(ValueError):
                    weekly.record_refresh(folder, folder)

    def test_scan_inputs_are_not_reduced(self):
        command = weekly.full_scan(checker.scan_command({'cvss_threshold': 7}, Path('/tmp/evidence')),
                                   Path('/tmp/db'), ROOT)
        for arg in ('-DskipProvidedScope=false', '-DskipSystemScope=false', '-DskipTestScope=false',
                    '-DfailBuildOnCVSS=7', '-DfailOnError=true', '-DautoUpdate=false',
                    '-Dformats=HTML,JSON,SARIF', '-DscanDirectory=target/security-inputs', checker.CHECK):
            self.assertIn(arg, command)
        self.assertEqual(1, sum(s.startswith('-DdataDirectory=') for s in command))

    def test_full_candidate_and_baseline_gate(self):
        stages = {key: 0 for key in weekly.required_stages(2)}
        for stage in ('update-1', 'baseline-bom', 'updated-bom', 'updated-tests', 'baseline-tests',
                      'baseline-build', 'updated-build', 'baseline-scan', 'updated-scan',
                      'baseline-evidence', 'updated-evidence', 'candidate-model', 'candidate-tree',
                      'policy-validation'):
            self.assertIn(stage, stages)
            with self.assertRaises(ValueError):
                weekly.require_success({**stages, stage: 1}, 2)
            with self.assertRaises(ValueError):
                weekly.require_success({k:v for k,v in stages.items() if k != stage}, 2)
        weekly.require_success(stages, 2)

    def test_requires_actual_named_reactor_methods(self):
        args = weekly.test_arguments(ROOT)
        self.assertIn('--reject-skipped', args)
        self.assertIn('io.ddd4j.quarkus.validation.FileValidationQuarkusTest#programmaticPolicyChecksContentAndProviders(Path)', args)
        self.assertEqual('.', args[-1])

    def test_real_patch_counts(self):
        key = ('pom.xml', 'lib:driver', 1)
        explicit = ('pom.xml', '#java.version', 4)
        self.assertEqual([], weekly.upgrades({key: '1.0.1'}, {key: '1.0.1'}))
        self.assertEqual([dict(coordinate='lib:driver', before='1.0.1', after='1.0.2')],
                         weekly.upgrades({key: '1.0.1', explicit: '17'}, {key: '1.0.2', explicit: '21'}))

    def test_update_isolation(self):
        flow = (ROOT / '.github/workflows/weekly-dependencies.yml').read_text()
        self.assertIn('DDD4J_QUARKUS_CI_REPO=$(mktemp -d', flow)
        self.assertIn('test "$(git -C project rev-parse HEAD)" = "$TARGET_SHA"', flow)
        for path in ('changes.json', 'candidate-pins.json', '*/security-manifest.json',
                     '*/dependency-check/dependency-check-report.sarif', '*/sbom/*/bom.json'):
            self.assertIn('/dependency-reports/' + path, flow)
        self.assertIn('!inputs.dry_run', flow)
        self.assertNotIn('continue-on-error', flow)

    def test_policy_preserves_platform_without_freezing_independent_updates(self):
        source = json.loads((ROOT / '.github/dependency-policy.json').read_bytes())
        for branch in ('master', 'feature/4.0.x', 'feature/3.3.x'):
            policy = checker.resolve_policy(source, branch)
            checker.protected_properties(ROOT, policy)
            commands = checker.update_commands(policy)
            self.assertEqual(11, len(commands))
            options = dict(a.split('=', 1) for a in commands[0] if '=' in a)
            protected = options['-DexcludeProperties'].split(',')
            for name in ('micrometer.version', 'grpc.version', 'byte-buddy.version', 'postgresql.version'):
                self.assertIn(name, protected)
            self.assertNotIn('hutool.version', protected)
            self.assertNotIn('dubbo.version', protected)
            self.assertIn('io.projectreactor:reactor-core', options['-Dexcludes'].split(','))
            self.assertNotIn('org.apache.rocketmq:rocketmq-remoting', options['-Dexcludes'].split(','))

    def test_build_failure_cannot_reuse_old_test_reports(self):
        with TemporaryDirectory() as d:
            root = Path(d)
            with patch.dict(os.environ, TARGET_SHA='b' * 40, JAVA_HOME='/scanner', BUILD_JAVA_HOME='/build'), \
                    patch.object(weekly.subprocess, 'run') as run:
                run.return_value.returncode = 1
                stages = {}
                weekly.verify_phase('updated', root, root, root, ['mvn'], ['install'], [], stages)
                self.assertEqual(stages, {'updated-bom': 1, 'updated-build': 1})
                self.assertEqual(run.call_args.args[0], ['mvn', 'clean', 'install'])
                self.assertEqual('/build', run.call_args.kwargs['env']['JAVA_HOME'])
                (root / 'updated').mkdir()
                with self.assertRaises(ValueError):
                    weekly.verify_phase('updated', root, root, root, [], [], [], {})
