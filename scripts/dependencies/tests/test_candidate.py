import importlib.util
import json
from pathlib import Path
import tempfile
import unittest

spec = importlib.util.spec_from_file_location('checker', Path(__file__).parents[1] / 'check_dependencies.py')
checker = importlib.util.module_from_spec(spec)
spec.loader.exec_module(checker)


class CandidateTests(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.model = self.root / 'model.xml'
        self.tree = self.root / 'tree.json'
        self.pin = 'io.github.easy4j:easyexcel'
        self.pins = {self.pin + suffix: '5.0.1' for suffix in ('', '-core', '-support', '-markdown', '-parent')}
        self.policy = checker.resolve_policy({'fixed_dependencies': self.pins}, 'main')
        self.project = ('<project xmlns="http://maven.apache.org/POM/4.0.0"><groupId>org.test</groupId>'
                        '<artifactId>app</artifactId><version>1</version>{}</project>')
        self.pom = self.root / 'pom.xml'
        self.pom.write_text(self.project.format(''))
        self.bom = ('<dependencyManagement><dependencies><dependency><groupId>io.github.easy4j</groupId>'
                    '<artifactId>easyexcel</artifactId><version>5.0.1</version></dependency>'
                    '</dependencies></dependencyManagement>')
        self.model.write_text(self.project.format(self.bom))
        self.module = dict(groupId='org.test', artifactId='app', version='1')
        self.tree.write_text(json.dumps(self.module))

    def check(self):
        evidence = checker.candidate_versions(self.model, self.tree, self.pins)
        checker.validate_updates(self.root, self.policy, {}, evidence)

    def test_bom_anchor_without_unused_companions(self):
        self.check()

    def test_missing_anchor_or_unrelated_pin_still_fails(self):
        self.model.write_text(self.project.format(''))
        with self.assertRaises(ValueError):
            self.check()
        self.model.write_text(self.project.format(self.bom))
        self.policy['fixed_dependencies']['other:required'] = '1'
        with self.assertRaises(ValueError):
            self.check()

    def test_mixed_family_rules_fail_even_if_companion_is_unused(self):
        self.policy['fixed_dependencies'][self.pin + '-support'] = '5.0.0'
        with self.assertRaises(ValueError):
            self.check()

    def test_module_override_and_partial_tree_fail(self):
        child = self.project.format(self.bom).replace('app<', 'child<')
        self.model.write_text('<projects>' + self.project.format(self.bom) + child + '</projects>')
        with self.assertRaises(ValueError):
            self.check()
        self.tree.write_text(json.dumps(self.module) + '\n' + json.dumps(dict(self.module, artifactId='child')))
        self.check()
        self.model.write_text(self.model.read_text().replace('5.0.1', '4.0.0', 1))
        with self.assertRaises(ValueError):
            self.check()

    def test_transitive_pins_and_direct_conflicts(self):
        dep = dict(groupId='io.github.easy4j', artifactId='easyexcel-core', version='5.0.1')
        self.tree.write_text(json.dumps(dict(self.module, children=[dep])))
        self.check()
        self.pom.write_text(self.project.format(self.bom.replace('5.0.1', '4.0.0')))
        with self.assertRaises(ValueError):
            self.check()
        self.pom.write_text(self.project.format(''))
        dep['version'] = '5.1.0'
        self.tree.write_text(json.dumps(dict(self.module, children=[dict(self.module, children=[dep])])))
        with self.assertRaises(ValueError):
            self.check()

    def test_patch_only_and_testcontainers_major_jump_rejected(self):
        for command in checker.update_commands(self.policy)[:2]:
            self.assertIn('-DallowMajorUpdates=false', command)
            self.assertIn('-DallowMinorUpdates=false', command)
            self.assertIn('-DallowDowngrade=false', command)
        props = '<properties><testcontainers.version>1.20.6</testcontainers.version></properties>'
        self.pom.write_text(self.project.format(props))
        before = checker.declared_versions(self.root)
        for version in ('2.0.5', '1.21.0', '1.20.8-rc1', '1.20.5'):
            self.pom.write_text(self.project.format(props.replace('1.20.6', version)))
            with self.assertRaises(ValueError, msg=version):
                checker.validate_updates(self.root, checker.resolve_policy({}, 'main'), before)
        self.pom.write_text(self.project.format(props.replace('1.20.6', '1.20.8')))
        checker.validate_updates(self.root, checker.resolve_policy({}, 'main'), before)
