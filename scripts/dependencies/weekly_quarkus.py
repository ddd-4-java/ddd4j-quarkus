"""Quarkus weekly checks, with the same inputs and report validators as the security gate."""
import hashlib
import json
import os
from pathlib import Path
import re
import shlex
import shutil
import subprocess
import sys

BOM = 'ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py'
CYCLONEDX = 'org.cyclonedx:cyclonedx-maven-plugin:2.9.2:makeAggregateBom'


def record_refresh(reports, folder):
    db = folder / 'odc.mv.db'
    if not db.is_file() or db.is_symlink() or not db.stat().st_size:
        raise ValueError('Missing vulnerability database')
    with db.open('rb') as stream:
        digest = hashlib.file_digest(stream, 'sha256').hexdigest()
    if digest != os.environ['WEEKLY_ODC_DIGEST']:
        raise ValueError('Unexpected database digest')
    proof = dict(sha=os.environ['TARGET_SHA'], run=os.environ['GITHUB_RUN_ID'],
                 attempt=os.environ['GITHUB_RUN_ATTEMPT'], digest=digest)
    (reports / 'refresh.json').write_text(json.dumps(proof, indent=2))


def full_scan(command, database, root):
    args = [v for v in command if not v.startswith(('-DautoUpdate=', '-Dformats=', '-DdataDirectory=', '-Dodc.outputDirectory='))]
    return [*args, '-DautoUpdate=false', '-DskipSystemScope=false', '-DscanDirectory=target/security-inputs',
            '-Dformats=HTML,JSON,SARIF', '-DdataDirectory=' + str(database),
            '-Dodc.outputDirectory=' + str(root / 'target/dependency-check')]


def required_stages(count):
    for index in range(count):
        yield 'update-' + str(index)
    for phase in ('baseline', 'updated'):
        for stage in ('bom', 'build', 'tests', 'quarkus-log', 'packages', 'runtime', 'build-test', 'inventory',
                      'products', 'scan', 'evidence'):
            yield phase + '-' + stage
    yield from ('effective-model', 'inherited-properties', 'candidate-model', 'candidate-tree', 'policy-validation')


def require_success(stages, count):
    if any(stages.get(stage) != 0 for stage in required_stages(count)) or any(stages.values()):
        raise ValueError('Incomplete weekly checks')


def upgrades(before, after):
    changes = set()
    for key, old in before.items():
        new = after.get(key)
        if not key[1].startswith('#') and new and old and new != old and '$' not in old + new:
            changes.add((key[1], old, new))
    return [dict(coordinate=name, before=old, after=new) for name, old, new in sorted(changes)]


def test_arguments(root):
    """Reuse the full reactor's named CI checks without executing workflow shell text."""
    ci = (root / '.github/workflows/ci.yml').read_text()
    body = ci.split('python3 scripts/verify-test-reports.py --reject-skipped', 1)[1]
    body = body.split('\n      - ', 1)[0]
    args = shlex.split(body)
    if (not args or args[-1] != '.' or len(args) < 3 or len(args) % 2 != 1
            or any(arg != '--require-test' for arg in args[:-1:2])):
        raise ValueError('Expected explicit reactor test selectors')
    return ['--reject-skipped', *args]


def verify_phase(phase, root, reports, database, mvn, build, scan, stages):
    """A clean install precedes each SBOM. Never use the previous phase's target or reports."""
    prefix = phase + '-'
    destination = reports / phase
    if destination.exists() or destination.is_symlink():
        raise ValueError('Pre-existing evidence directory')
    python = [sys.executable, '-B']
    java = os.environ['JAVA_HOME']
    build_java = os.environ['BUILD_JAVA_HOME']
    env = dict(os.environ, GITHUB_SHA=os.environ['TARGET_SHA'])

    def step(name, command, scanner=False):
        key = prefix + name
        settings = env.copy()
        settings['JAVA_HOME'] = java if scanner else build_java
        settings['PATH'] = settings['JAVA_HOME'] + '/bin:' + settings['PATH']
        log = reports / (key + '.log')
        with log.open('w') as output:
            code = subprocess.run(command, cwd=root, env=settings, stdout=output, stderr=subprocess.STDOUT).returncode
        stages[key] = code
        print(key, 'failed' if code else 'passed', flush=True)
        if code:
            from check_dependencies import failure_category
            print(key, failure_category(log), flush=True)
        return code == 0

    step('bom', [*python, BOM])
    if not step('build', [*mvn, 'clean', *build]):
        return
    step('tests', [*python, 'scripts/verify-test-reports.py', *test_arguments(root)])
    step('quarkus-log', [*python, 'scripts/verify-quarkus-log.py', '--reject-settings-problems',
                         str(reports / (prefix + 'build.log'))])
    step('packages', [*python, 'scripts/maintenance_parity.py', '--packages'])
    for scope in ('runtime', 'build-test'):
        include = str(scope == 'build-test').lower()
        if not step(scope, [*mvn, CYCLONEDX, '-DoutputDirectory=target/sbom/' + scope,
                            '-DoutputName=bom', '-DoutputFormat=all', '-DincludeBomSerialNumber=true',
                            '-DincludeTestScope=' + include, '-DincludeProvidedScope=' + include,
                            '-DincludeSystemScope=' + include, '-Dcyclonedx.skipAttach=true']):
            return
    if not step('inventory', [*python, 'scripts/security_inventory.py']):
        return
    command = [*mvn, *full_scan(scan, database, root)]
    if not step('products', [*python, 'scripts/security_products.py', *command], True):
        return
    step('scan', [*command, '-DsuppressionFile=' + str(root / 'target/odc-product-mapping.xml')], True)
    if not step('evidence', [*python, 'scripts/verify-security-reports.py'], True):
        return
    target = root / 'target'
    manifest = json.loads((target / 'security-manifest.json').read_bytes())
    expected = {'dependency-check/dependency-check-report.' + ext for ext in ('json', 'html', 'sarif')}
    expected.update(f'sbom/{scope}/bom.{ext}' for scope in ('runtime', 'build-test') for ext in ('xml', 'json'))
    if set(manifest['sha256']) != expected or manifest['sha'] != env['GITHUB_SHA'] or not manifest['scannedJars']:
        raise ValueError('Invalid manifest')
    if manifest['run'] != env['GITHUB_RUN_ID'] or manifest['attempt'] != env['GITHUB_RUN_ATTEMPT']:
        raise ValueError('Invalid manifest')
    for path in sorted(expected):
        source = target / path
        if source.resolve() != source or hashlib.sha256(source.read_bytes()).hexdigest() != manifest['sha256'][path]:
            raise ValueError('Changed security evidence')
        (destination / path).parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, destination / path)
    shutil.copyfile(target / 'security-manifest.json', destination / 'security-manifest.json')
    for name, pattern in [('tests', r'test reports verified: files=\d+ tests=\d+ executed=\d+ skipped=0 failures=0 errors=0'),
                          ('bom', r'BOM arbitration verified in \d+ reactor leaves: [\w. ,/-]+')]:
        text = (reports / (prefix + name + '.log')).read_text(errors='replace')
        lines = re.findall(pattern, text)
        if len(lines) != (2 if name == 'bom' else 1):
            stages[prefix + name] = 1
        else:
            (destination / (name + '.txt')).write_text('\n'.join(lines) + '\n')
            print(*lines, sep='\n')
    print(phase, 'verified JARs', manifest['scannedJars'], flush=True)
