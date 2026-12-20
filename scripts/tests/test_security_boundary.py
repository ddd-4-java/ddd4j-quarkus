"""Protect source, declared dependencies and the effective inventory independently."""
import re
import subprocess
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class SecurityBoundary(unittest.TestCase):
    def test_auth_modules(self):
        auth = ET.parse(ROOT / 'ddd4j-quarkus-auth/pom.xml')
        self.assertCountEqual([m.text for m in auth.findall('./{*}modules/{*}module')],
                              ['ddd4j-quarkus-auth-' + name for name in ('jwt', 'satoken', 'shiro')])

    def test_sources(self):
        paths = subprocess.check_output(['git', 'ls-files', '-z', '--cached', '--others',
                                         '--exclude-standard', '--', '*.java', '*pom.xml'], cwd=ROOT, text=True)
        for path in paths.split('\0'):
            if not path or not (ROOT / path).exists():
                continue
            source = (ROOT / path).read_text()
            if path.endswith('.java'):
                self.assertNotRegex(source, r'\borg\.springframework\.|io\.smallrye\.jwt\.', path)
            else:
                for dep in ET.fromstring(source).iterfind('.//{*}dependency'):
                    group = dep.findtext('{*}groupId', '').strip()
                    artifact = dep.findtext('{*}artifactId', '').strip()
                    self.assertFalse(re.match(r'org\.springframework(\.|$)', group)
                                     or artifact.startswith(('quarkus-spring-', 'quarkus-smallrye-jwt'))
                                     or artifact in ('ddd4j-auth-security', 'ddd4j-quarkus-auth-security'),
                                     f'{path}: {group}:{artifact}')

    def test_inventory(self):
        import sys
        sys.path.insert(0, str(ROOT / 'scripts'))
        try:
            from security_boundary import check_component
        finally:
            sys.path.pop(0)
        for purl in ('org.springframework/spring-core', 'org.springframework.security/spring-security-web',
                     'org.springframework.boot/spring-boot', 'io.quarkus/quarkus-spring-data-jpa',
                     'io.ddd4j/ddd4j-auth-security', 'io.quarkus/quarkus-smallrye-jwt'):
            with self.assertRaises(ValueError):
                check_component('pkg:maven/' + purl + '@1?type=jar')
        check_component('pkg:maven/io.quarkus/quarkus-security@1?type=jar')
