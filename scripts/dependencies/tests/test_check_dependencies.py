import importlib.util
import pathlib
import unittest

spec = importlib.util.spec_from_file_location('checker', pathlib.Path(__file__).parents[1] / 'check_dependencies.py')
checker = importlib.util.module_from_spec(spec)
spec.loader.exec_module(checker)



class WeeklyAccessTests(unittest.TestCase):
    workflow = (pathlib.Path(__file__).parents[3] / '.github/workflows/weekly-dependencies.yml').read_text()

    def discover(self, branches):
        """执行工作流实际使用的分支发现脚本，模拟 GitHub 分页结果。"""
        import json
        import subprocess
        script = self.workflow.split('          script: |\n', 1)[1].split('\n\n  ', 1)[0]
        harness = """
            const output = {};
            const context = {sha: 'scheduled', repo: {}};
            const github = {rest: {repos: {}}, paginate: async () => JSON.parse(process.argv[1])};
            const core = {setOutput: (k, v) => output[k] = JSON.parse(v).include,
                summary: {addHeading() {return this}, addTable() {return this}, write() {}}};
            (async () => {
        """ + script + """
            console.log(JSON.stringify(output));
            })().catch(e => {console.error(e.message); process.exitCode = 1;});
        """
        result = subprocess.run(['node', '-e', harness, json.dumps(branches)], text=True, capture_output=True)
        if result.returncode:
            raise ValueError(result.stderr)
        return json.loads(result.stdout)

    def setUp(self):
        self.targets = [{'name': name, 'protected': True, 'commit': {'sha': 'scheduled'}}
                        for name in ('master', 'feature/3.3.x', 'feature/4.0.x')]

    def test_read_access_does_not_enable_proposals(self):
        for name in ('master-copy', 'feature/4.0.X', 'fix/test', 'automation/dependencies/bot'):
            self.targets.append({'name': name, 'protected': True, 'commit': {'sha': 'scheduled'}})
        result = self.discover(self.targets)
        self.assertEqual(6, len(result['matrix']))
        self.assertEqual([b['branch'] for b in result['matrix'] if b['canRead']],
                         ['master', 'feature/3.3.x', 'feature/4.0.x'])
        self.assertEqual([b['branch'] for b in result['trusted']], ['feature/3.3.x', 'feature/4.0.x'])
        self.assertIn('always() && matrix.trusted && !inputs.dry_run', self.workflow)
        self.assertIn('fromJSON(needs.branches.outputs.trusted)', self.workflow)
        self.assertIn('.protected and .commit.sha == $sha', self.workflow)

    def test_moved_or_unprotected_heads_fail_before_secrets(self):
        for row in self.targets:
            with self.subTest(branch=row['name']):
                with self.assertRaisesRegex(ValueError, 'protected'):
                    self.discover([{**b, 'protected': b != row} for b in self.targets])
        self.targets[0]['commit']['sha'] = 'moved'
        with self.assertRaisesRegex(ValueError, 'master'):
            self.discover(self.targets)

    def test_update_isolated_and_database_verified(self):
        pre, updater = self.workflow.split('\n  update-nvd:\n')
        updater, check = updater.split('\n  check:\n')
        self.assertIn("github.ref == 'refs/heads/master' && github.ref_protected", pre)
        self.assertIn('needs: branches', updater)
        self.assertNotIn('checkout', updater)
        self.assertNotIn('MAVEN_SETTINGS_XML', updater)
        self.assertEqual(1, updater.count('secrets.NVD_API_KEY'))
        self.assertNotIn('NVD_API_KEY', pre + check)
        self.assertIn(checker.CHECK.replace(':aggregate', ':update-only'), updater)
        for flag in ('-DnvdApiKeyEnvironmentVariable=NVD_API_KEY', '-DnvdValidForHours=0', '-DfailOnError=true'):
            self.assertIn(flag, updater)
        self.assertIn('if: matrix.canRead\n        env:\n          MAVEN_SETTINGS_XML:', check)
        self.assertEqual(1, self.workflow.count('secrets.MAVEN_SETTINGS_XML'))
        self.assertIn('fail-on-cache-miss: true', check)
        self.assertIn('sha256sum --check', check)
        self.assertIn('needs.update-nvd.outputs.digest', check)

    def test_only_prepared_database_disables_inline_update(self):
        import tempfile
        policy = {'cvss_threshold': 7}
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            self.assertNotIn('-DautoUpdate=false', checker.scan_command(policy, root))
            with self.assertRaises(ValueError):
                checker.scan_command(policy, root, root)
            (root / 'odc.mv.db').write_bytes(b'test')
            command = checker.scan_command(policy, root, root)
            for flag in ('-DautoUpdate=false', '-DdataDirectory=' + str(root),
                         '-DfailBuildOnCVSS=7', '-DfailOnError=true', '-DskipTestScope=false', '-DskipProvidedScope=false'):
                self.assertIn(flag, command)



class PolicyTests(unittest.TestCase):
    def test_branch_overrides_merge_pins_and_exclusions(self):
        policy = {'fixed_properties': {'a.version': '1'}, 'exclude': ['spring:*'],
                  'branches': {'legacy': {'fixed_properties': {'b.version': '2'}, 'exclude': ['legacy:*']}}}
        resolved = checker.resolve_policy(policy, 'legacy')
        self.assertEqual(resolved['fixed_properties'], {'a.version': '1', 'b.version': '2'})
        self.assertEqual(resolved['exclude'], ['spring:*', 'legacy:*'])

    def test_pins_are_excluded_from_latest_and_applied_explicitly(self):
        policy = checker.resolve_policy({'fixed_dependencies': {'a:b': '1.2'},
                                       'fixed_properties': {'c.version': '3'}, 'exclude': ['spring:*']}, 'main')
        commands = checker.update_commands(policy)
        self.assertTrue(any('a:b' in arg and arg.startswith('-Dexcludes=') for cmd in commands for arg in cmd))
        self.assertTrue(any('-Dproperty=c.version' in cmd and '-DnewVersion=3' in cmd for cmd in commands))
        self.assertTrue(any('-Dincludes=a:b' in cmd and '-DdepVersion=1.2' in cmd for cmd in commands))
        self.assertTrue(all('-DallowSnapshots=false' in cmd for cmd in commands))

    def test_unknown_policy_key_fails(self):
        with self.assertRaises(ValueError):
            checker.resolve_policy({'exlcude': ['spring:*']}, 'main')

    def test_unsafe_or_wildcard_fixed_coordinates_fail(self):
        for coordinate in ['a:*', 'a:b,c:d', '-Dx=y', 'a']:
            with self.subTest(coordinate=coordinate), self.assertRaises(ValueError):
                checker.resolve_policy({'fixed_dependencies': {coordinate: '1'}}, 'main')

    def test_scan_keeps_pinned_and_excluded_components(self):
        command = checker.scan_command({'cvss_threshold': 7}, pathlib.Path('/tmp/reports'))
        self.assertIn('-DfailBuildOnCVSS=7', command)
        self.assertFalse(any(arg.startswith('-Dexcludes') for arg in command))

class ValidationTests(unittest.TestCase):
    def test_fixed_dependency_must_exist_and_take_effect(self):
        import tempfile
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            (root / 'pom.xml').write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><properties><v>1</v></properties><dependencies><dependency><groupId>a</groupId><artifactId>b</artifactId><version>${v}</version></dependency></dependencies></project>')
            policy = checker.resolve_policy({'fixed_dependencies': {'a:b': '2'}}, 'main')
            with self.assertRaises(ValueError):
                checker.validate_updates(root, policy, {})
            (root / 'pom.xml').write_text((root / 'pom.xml').read_text().replace('<v>1</v>', '<v>2</v>'))
            checker.validate_updates(root, policy, {})

    def test_excluded_shared_property_must_not_change(self):
        import tempfile
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            pom = root / 'pom.xml'
            pom.write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><properties><v>1</v></properties><dependencies><dependency><groupId>spring</groupId><artifactId>core</artifactId><version>${v}</version></dependency></dependencies></project>')
            policy = checker.resolve_policy({'exclude': ['spring:*']}, 'main')
            before = checker.declared_versions(root)
            pom.write_text(pom.read_text().replace('<v>1</v>', '<v>2</v>'))
            with self.assertRaises(ValueError):
                checker.validate_updates(root, policy, before)

    def test_inherited_dependency_property_is_materialized_but_spring_is_protected(self):
        import tempfile
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            (root / 'pom.xml').write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><properties><revision>1</revision></properties><dependencies><dependency><groupId>io.undertow</groupId><artifactId>undertow-core</artifactId><version>${undertow.version}</version></dependency><dependency><groupId>org.springframework</groupId><artifactId>spring-core</artifactId><version>${spring.version}</version></dependency></dependencies></project>')
            effective = root / 'effective.xml'
            effective.write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><properties><undertow.version>2.3.0.Final</undertow.version><spring.version>6.0.0</spring.version></properties></project>')
            policy = checker.resolve_policy({'exclude': ['org.springframework*:*'], 'exclude_properties': ['spring*']}, 'main')
            checker.materialize_inherited_properties(root, policy, effective)
            text = (root / 'pom.xml').read_text()
            self.assertIn('<undertow.version>2.3.0.Final</undertow.version>', text)
            self.assertNotIn('<spring.version>', text)

    def test_fixed_property_overrides_artifact_exclusion(self):
        import tempfile
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            pom = root / 'pom.xml'
            pom.write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><properties><spring.version>1</spring.version></properties><dependencies><dependency><groupId>spring</groupId><artifactId>core</artifactId><version>${spring.version}</version></dependency></dependencies></project>')
            policy = checker.resolve_policy({'exclude': ['spring:*'], 'exclude_properties': ['spring.version'], 'fixed_properties': {'spring.version': '2'}}, 'main')
            before = checker.declared_versions(root)
            pom.write_text(pom.read_text().replace('<spring.version>1</spring.version>', '<spring.version>2</spring.version>'))
            checker.validate_updates(root, policy, before)


class PipelineTests(unittest.TestCase):
    def run_pipeline(self, failed_scan_index=None, fail_update=False, missing_reports=False, tree_status=None,
                     pinned=False, stale=False, options=None):
        import contextlib
        import io
        import json
        import os
        import subprocess
        import tempfile
        from unittest.mock import patch
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            project = root / 'project'
            project.mkdir()
            (project / 'pom.xml').write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>example</groupId><artifactId>app</artifactId><version>1</version></project>')
            policy = root / 'policy.json'
            policy.write_text(json.dumps({'fixed_dependencies': {'example:pin': '1'}} if tree_status is not None else {}))
            reports = root / 'reports'
            scans = []
            inherited = project / 'target' / 'dependency-check'
            if stale:
                inherited.mkdir(parents=True)
                (inherited / 'dependency-check-report.json').write_text('old')

            def execute(command, **kwargs):
                code = 0
                if options is not None and 'env' in kwargs:
                    options[pathlib.Path(kwargs['stdout'].name).stem] = kwargs['env'].get('MAVEN_OPTS')
                if tree_status is not None and any(arg.endswith(':effective-pom') for arg in command):
                    model = pathlib.Path(next(arg.split('=', 1)[1] for arg in command if arg.startswith('-Doutput=')))
                    model.write_text((project / 'pom.xml').read_text().replace(
                        '</project>', '<dependencyManagement><dependencies><dependency><groupId>example</groupId>'
                        '<artifactId>pin</artifactId><version>1</version></dependency></dependencies>'
                        '</dependencyManagement></project>'))
                if any(arg.endswith(':tree') for arg in command):
                    tree = pathlib.Path(next(arg.split('=', 1)[1] for arg in command if arg.startswith('-DoutputFile=')))
                    tree.write_text(json.dumps(dict(groupId='example', artifactId='app', version='1')))
                    code = tree_status
                if checker.CHECK in command:
                    scans.append(command)
                    directory = pathlib.Path(next(arg.split('=', 1)[1] for arg in command if arg.startswith('-Dodc.outputDirectory=')))
                    if pinned:
                        directory = inherited
                    directory.mkdir(parents=True, exist_ok=True)
                    if not missing_reports:
                        (directory / 'dependency-check-report.html').write_text('<html></html>')
                        (directory / 'dependency-check-report.json').write_text('{"dependencies": [{"fileName": "fixture.jar"}]}')
                    if len(scans) == failed_scan_index:
                        code = 1
                if fail_update and any(arg.endswith(':update-properties') for arg in command):
                    code = 1
                return subprocess.CompletedProcess(command, code)

            argv = ['check', '--root', str(project), '--policy', str(policy), '--branch', 'main', '--reports', str(reports)]
            with patch('sys.argv', argv), patch.object(checker.subprocess, 'run', side_effect=execute), patch.dict(os.environ, {'GITHUB_OUTPUT': str(root / 'output')}), contextlib.redirect_stdout(io.StringIO()):
                exit_code = checker.main()
            if pinned and not stale:
                for stage in ('baseline', 'updated'):
                    directory = reports / stage
                    self.assertTrue((directory / 'dependency-check-report.html').is_file())
                    self.assertTrue((directory / 'dependency-check-report.json').is_file())
            if stale:
                self.assertEqual('old', (inherited / 'dependency-check-report.json').read_text())
            return exit_code, json.loads((reports / 'result.json').read_text()), len(scans)

    def test_heap_override_is_limited_to_full_reactor_model(self):
        import os
        from unittest.mock import patch
        options = {}
        initial = '-Dfile.encoding=UTF-8 -Xmx1024m'
        with patch.dict(os.environ, {'MAVEN_OPTS': initial}):
            code, _, scans = self.run_pipeline(tree_status=0, options=options)
        self.assertEqual((0, 2), (code, scans))
        self.assertEqual(initial + ' -Xmx4608m', options.pop('candidate-model'))
        self.assertTrue({'effective-model', 'candidate-tree', 'baseline-scan', 'updated-scan'} <= options.keys())
        self.assertEqual({initial}, set(options.values()))

    def test_inherited_report_directory_preserves_both_scans_and_exit_codes(self):
        code, report, scans = self.run_pipeline(pinned=True)
        self.assertEqual((0, True, 2), (code, report['pr_ready'], scans))
        code, report, scans = self.run_pipeline(pinned=True, failed_scan_index=2)
        self.assertEqual((1, False, 2), (code, report['pr_ready'], scans))
        self.assertEqual(1, report['stages']['updated-scan'])

    def test_stale_inherited_output_blocks_candidate(self):
        code, report, scans = self.run_pipeline(pinned=True, stale=True)
        self.assertEqual((1, False, 0), (code, report['pr_ready'], scans))

    def test_report_symlinks_and_mixed_outputs_are_rejected(self):
        import tempfile
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            source, destination = root / 'source', root / 'result'
            source.mkdir()
            destination.mkdir()
            (source / 'dependency-check-report.html').write_text('html')
            link = source / 'dependency-check-report.json'
            link.symlink_to(source / 'dependency-check-report.html')
            with self.assertRaises(ValueError):
                checker.collect_reports(source, destination)
            link.unlink()
            link.write_text('{}')
            (destination / 'dependency-check-report.html').write_text('other')
            with self.assertRaises(ValueError):
                checker.collect_reports(source, destination)

    def test_log_categories_never_copy_maven_output(self):
        import tempfile
        with tempfile.TemporaryDirectory() as directory:
            log = pathlib.Path(directory) / 'scan.log'
            for reason, label in [('Java heap space', 'heap'), ('HTTP Status: 429', 'rate-limit'),
                                  ('Unable to update NVD', 'nvd-update'), ('Non-resolvable parent POM', 'model-resolution'),
                                  ('CVSS score greater than or equal', 'cvss'), ('unknown', 'maven')]:
                log.write_text('private build details ' + reason)
                self.assertEqual(label, checker.failure_category(log))

    def test_candidate_requires_successful_post_update_resolution(self):
        code, report, scans = self.run_pipeline(tree_status=0)
        self.assertEqual((0, True, 2), (code, report['pr_ready'], scans))
        code, report, scans = self.run_pipeline(tree_status=1)
        self.assertEqual((1, False, 1), (code, report['pr_ready'], scans))
        self.assertEqual(1, report['stages']['candidate-tree'])

    def test_original_vulnerability_keeps_ci_failed_but_allows_fixed_candidate_pr(self):
        exit_code, report, scans = self.run_pipeline(failed_scan_index=1)
        self.assertEqual(exit_code, 1)
        self.assertTrue(report['pr_ready'])
        self.assertEqual(scans, 2)

    def test_vulnerable_candidate_blocks_pr(self):
        exit_code, report, scans = self.run_pipeline(failed_scan_index=2)
        self.assertEqual(exit_code, 1)
        self.assertFalse(report['pr_ready'])
        self.assertEqual(scans, 2)

    def test_failed_upgrade_preserves_baseline_scan_and_blocks_pr(self):
        exit_code, report, scans = self.run_pipeline(fail_update=True)
        self.assertEqual(exit_code, 1)
        self.assertFalse(report['pr_ready'])
        self.assertEqual(scans, 1)

    def test_missing_scan_reports_block_pr_even_if_maven_returns_success(self):
        exit_code, report, scans = self.run_pipeline(missing_reports=True)
        self.assertEqual(exit_code, 1)
        self.assertFalse(report['pr_ready'])
        self.assertEqual(scans, 2)


if __name__ == '__main__':
    unittest.main()
