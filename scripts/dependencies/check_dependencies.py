#!/usr/bin/env python3
"""按分支策略更新 Maven 依赖，分别记录构建与漏洞扫描结果。"""
import argparse
import base64
import fnmatch
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET

VERSIONS = 'org.codehaus.mojo:versions-maven-plugin:2.23.0:'
CHECK = 'org.owasp:dependency-check-maven:13.0.0:aggregate'
KEYS = {'exclude', 'exclude_properties', 'fixed_properties', 'fixed_dependencies', 'cvss_threshold', 'branches'}
INTERNAL_PROPERTIES = {'revision', 'changelist', 'sha1', 'java.version', 'maven.version',
                       'maven.compiler.source', 'maven.compiler.target', 'maven.compiler.release'}


def runtime_config(root):
    """读取目标分支工具链；无 Maven 项目显式标记，不猜测 JDK。"""
    if not (root / 'pom.xml').is_file():
        return {'project': 'false', 'java': '21', 'maven': '3.9.16'}
    node = ET.parse(root / 'pom.xml').getroot()
    for element in node.iter():
        element.tag = element.tag.rsplit('}', 1)[-1]
    values = {child.tag: child.text or '' for child in node.findall('./properties/*')}
    version = next((values[key] for key in ('java.version', 'maven.compiler.release', 'maven.compiler.source')
                    if key in values and '${' not in values[key]), '')
    if version == '1.8':
        version = '8'
    if not re.fullmatch(r'[0-9]+', version):
        parent_group = node.findtext('parent/groupId', '')
        parent_version = node.findtext('parent/version', '')
        if parent_group == 'org.springframework.boot' and re.match(r'[23]\.', parent_version):
            version = '8' if parent_version.startswith('2.') else '17'
        elif parent_group == 'io.ddd4j.boot' and re.match(r'[234]\.', parent_version):
            version = {'2': '8', '3': '17', '4': '21'}[parent_version[0]]
        else:
            raise ValueError('目标 POM 未声明可识别的 Java 基线')
    return {'project': 'true', 'java': version,
            'maven': '4.0.0-rc-7' if node.findtext('modelVersion') == '4.1.0' else '3.9.16'}


def maven_command(root):
    """优先使用目标分支 Wrapper；历史分支使用 CI 校验下载的 Maven。"""
    if (root / 'mvnw-quarkus').is_file():
        return ['bash', './mvnw-quarkus']
    return ['bash', './mvnw'] if (root / 'mvnw').is_file() else ['mvn']


REPORT_FILES = ('dependency-check-report.json', 'dependency-check-report.html')


def contains_report(directory):
    return any((directory / name).exists() or (directory / name).is_symlink() for name in REPORT_FILES)


def collect_reports(inherited, destination):
    """只接收本次扫描在一个目录内生成的完整报告，保留失败扫描的证据。"""
    if inherited.is_symlink() or destination.is_symlink():
        raise ValueError('报告目录不能是符号链接')
    sources = [path for path in (inherited, destination) if contains_report(path)]
    if len(sources) != 1:
        raise ValueError('缺少扫描报告或报告来自多个目录')
    source = sources[0]
    for name in REPORT_FILES:
        report = source / name
        if report.is_symlink() or not report.is_file() or not report.stat().st_size:
            raise ValueError('扫描报告不完整')
    if source == inherited:
        destination.mkdir(parents=True, exist_ok=True)
        for name in REPORT_FILES:
            shutil.move(str(source / name), str(destination / name))
    validate_scan_report(destination / REPORT_FILES[0])


def failure_category(path):
    """工作流不归档 Maven 日志，只输出固定类别，避免泄漏配置。"""
    with path.open(errors='replace') as log:
        for line in log:
            if 'Java heap space' in line or 'OutOfMemoryError' in line:
                return 'heap'
            if 'HTTP Status: 429' in line or 'status code: 429' in line:
                return 'rate-limit'
            if 'CVSS score greater than or equal' in line:
                return 'cvss'
            if 'Unable to update NVD' in line or 'Error updating the NVD' in line:
                return 'nvd-update'
            if 'Non-resolvable parent POM' in line or 'Non-resolvable import POM' in line:
                return 'model-resolution'
    return 'maven'


def validate_scan_report(path):
    """要求真实、非空的依赖扫描报告，空扫描不能作为无漏洞证明。"""
    report = json.loads(path.read_text())
    if not isinstance(report, dict) or not isinstance(report.get('dependencies'), list) or not report['dependencies']:
        raise ValueError('扫描报告缺少非空 dependencies')


def configure_settings(value, path):
    """兼容原文和 base64 Maven settings，不输出凭据。"""
    if not value.strip():
        return
    if not value.lstrip().startswith('<'):
        value = base64.b64decode(value, validate=True).decode('utf-8')
    node = ET.fromstring(value)
    if node.tag.rsplit('}', 1)[-1] != 'settings':
        raise ValueError('Maven settings 根节点错误')
    path.parent.mkdir(parents=True, exist_ok=True)
    path.touch(mode=0o600, exist_ok=True)
    path.chmod(0o600)
    path.write_text(value)


def resolve_policy(raw, branch):
    """合并公共策略和精确匹配的分支策略，拒绝拼写错误。"""
    if not isinstance(raw, dict):
        raise ValueError('策略必须是 JSON 对象')
    override = {}
    for pattern, layer in raw.get('branches', {}).items():
        if not isinstance(layer, dict) or set(layer) - (KEYS - {'branches'}):
            raise ValueError('非法分支策略: ' + pattern)
        if fnmatch.fnmatchcase(branch, pattern):
            for key, value in layer.items():
                if key in ('fixed_properties', 'fixed_dependencies'):
                    override[key] = {**override.get(key, {}), **value}
                elif key in ('exclude', 'exclude_properties'):
                    override[key] = override.get(key, []) + value
                else:
                    override[key] = value
    for obj in (raw, override):
        if set(obj) - KEYS:
            raise ValueError('未知策略字段: ' + str(set(obj) - KEYS))
    result = {}
    for key in ('exclude', 'exclude_properties'):
        result[key] = list(dict.fromkeys(raw.get(key, []) + override.get(key, [])))
        if any(not isinstance(v, str) or ',' in v or not v for v in result[key]):
            raise ValueError('排除规则必须是非空字符串，且不得含逗号')
    for key in ('fixed_properties', 'fixed_dependencies'):
        result[key] = {**raw.get(key, {}), **override.get(key, {})}
        for name, version in result[key].items():
            pattern = r'[\w.-]+:[\w.-]+' if key == 'fixed_dependencies' else r'[\w.-]+'
            if not re.fullmatch(pattern, name) or not isinstance(version, str) or not re.fullmatch(r'[\w.+-]+', version):
                raise ValueError('非法固定版本规则: ' + name)
    result['cvss_threshold'] = override.get('cvss_threshold', raw.get('cvss_threshold', 7))
    if not 0 <= float(result['cvss_threshold']) <= 10:
        raise ValueError('CVSS 阈值必须在 0 到 10 之间')
    if set(result['fixed_properties']) & INTERNAL_PROPERTIES:
        raise ValueError('不能通过依赖更新策略修改项目或工具链版本')
    result['exclude_properties'] += sorted(INTERNAL_PROPERTIES)
    return result


def update_commands(policy):
    """生成无 shell 插值的 Maven 参数；固定版本优先于排除。"""
    common = ['-DgenerateBackupPoms=false', '-Dversions.skip=false', '-DprocessDependencies=true',
              '-DprocessDependencyManagement=true', '-DallowSnapshots=false', '-DallowPreReleases=false',
              '-DprocessParent=true', '-DexcludeReactor=true', '-DallowMajorUpdates=false',
              '-DallowMinorUpdates=false', '-DallowIncrementalUpdates=true', '-DallowDowngrade=false',
              '-Dmaven.version.ignore=' + PREVIEW]
    excludes = policy['exclude'] + list(policy['fixed_dependencies'])
    if excludes:
        common.append('-Dexcludes=' + ','.join(excludes))
    prop_excludes = policy['exclude_properties'] + list(policy['fixed_properties'])
    property_args = ['-DexcludeProperties=' + ','.join(prop_excludes)] if prop_excludes else []
    commands = [[VERSIONS + 'update-properties', *common, *property_args],
                [VERSIONS + 'use-latest-versions', *common]]
    # 固定规则单独应用，不能被公共排除规则拦截。
    pin_common = [arg for arg in common if not arg.startswith('-Dexcludes=')]
    for name, version in policy['fixed_properties'].items():
        commands.append([VERSIONS + 'set-property', *pin_common, '-Dproperty=' + name, '-DnewVersion=' + version])
    for name, version in policy['fixed_dependencies'].items():
        commands.append([VERSIONS + 'use-dep-version', *pin_common, '-Dincludes=' + name,
                         '-DdepVersion=' + version, '-DforceVersion=true', '-DprocessProperties=true'])
    return commands


def scan_command(policy, output, database=None):
    """扫描所有解析依赖；升级排除规则不得成为漏洞抑制规则。"""
    if database is not None:
        data = database / 'odc.mv.db'
        if not data.is_file() or not data.stat().st_size:
            raise ValueError('本轮更新的扫描数据库缺失或为空')
    return [CHECK, '-DfailBuildOnCVSS=' + str(policy['cvss_threshold']), '-DfailOnError=true',
            '-DskipTestScope=false', '-DskipProvidedScope=false', '-DossindexAnalyzerEnabled=false',
            '-Ddependency-check.skip=false', '-Dformats=HTML,JSON', '-Dodc.outputDirectory=' + str(output),
            '-DdataDirectory=' + str(database or Path.home() / '.cache/dependency-check'),
            *(['-DautoUpdate=false'] if database is not None else [])]


def protected_properties(root, policy):
    """把属性通配符展开成 Versions 插件接受的精确属性名。"""
    names = set()
    shared = set()
    for pom in root.rglob('pom.xml'):
        if 'target' in pom.parts or '.git' in pom.parts:
            continue
        tree = ET.parse(pom)
        ns = {'m': tree.getroot().tag.split('}')[0][1:]}
        for props in tree.findall('.//m:properties', ns):
            names.update(child.tag.split('}')[-1] for child in props)
        for dep in tree.findall('.//m:dependency', ns) + tree.findall('.//m:parent', ns):
            coordinate = dep.findtext('m:groupId', '', ns) + ':' + dep.findtext('m:artifactId', '', ns)
            if coordinate not in policy['fixed_dependencies'] and any(fnmatch.fnmatchcase(coordinate, pattern) for pattern in policy['exclude']):
                shared.update(re.findall(r'\$\{([^}]+)\}', dep.findtext('m:version', '', ns)))
    missing = set(policy['fixed_properties']) - names
    if missing:
        raise ValueError('固定属性在分支源码中不存在: ' + ','.join(sorted(missing)))
    policy['exclude_properties'] = sorted(shared | {name for name in names if any(
        fnmatch.fnmatchcase(name, pattern) for pattern in policy['exclude_properties'])})


def declared_versions(root):
    """读取源码声明及本地父 POM 属性，用于防止共享属性绕过排除规则。"""
    result = {}
    cache = {}

    def properties(pom, seen):
        if pom in seen:
            raise ValueError('本地父 POM 循环: ' + str(pom))
        if pom in cache:
            return cache[pom]
        tree = ET.parse(pom)
        node = tree.getroot()
        ns = {'m': node.tag.split('}')[0][1:]}
        values = {}
        relative = node.findtext('m:parent/m:relativePath', default='../pom.xml', namespaces=ns)
        parent = (pom.parent / relative).resolve() if relative else None
        if parent and parent != pom and root in parent.parents and parent.is_file():
            values.update(properties(parent, seen | {pom}))
        for props in tree.findall('./m:properties', ns):
            values.update({child.tag.split('}')[-1]: child.text or '' for child in props})
        cache[pom] = values
        return values

    for pom in sorted(root.rglob('pom.xml')):
        if 'target' in pom.parts or '.git' in pom.parts:
            continue
        tree = ET.parse(pom)
        ns = {'m': tree.getroot().tag.split('}')[0][1:]}
        values = properties(pom, set())
        file = str(pom.relative_to(root))
        for index, dep in enumerate(tree.findall('.//m:dependency', ns) + tree.findall('.//m:parent', ns)):
            coordinate = dep.findtext('m:groupId', default='', namespaces=ns) + ':' + dep.findtext('m:artifactId', default='', namespaces=ns)
            version = dep.findtext('m:version', default='', namespaces=ns)
            for _ in range(20):
                resolved = re.sub(r'\$\{([^}]+)\}', lambda m: values.get(m.group(1), m.group(0)), version)
                if resolved == version:
                    break
                version = resolved
            result[(file, coordinate, index)] = version
        for props in tree.findall('.//m:properties', ns):
            for index, child in enumerate(props):
                result[(file, '#' + child.tag.split('}')[-1], index)] = child.text or ''
        result[(file, '#project.version', -1)] = tree.getroot().findtext('m:version', '', ns)
    return result


EASYEXCEL = 'io.github.easy4j:easyexcel'
COMPANIONS = {EASYEXCEL + suffix for suffix in ('-parent', '-core', '-support', '-markdown')}
PREVIEW = r'(?i).*[.-](?:alpha|beta|milestone|m|rc|cr|ea|snapshot|preview)(?:[.-]?\d+)*'


def candidate_versions(model, tree, pins):
    """收集升级后的受管版本和传递版本，逐模块核对两份证据的完整性。"""
    versions = {}
    projects = set()
    for _, project in ET.iterparse(model):
        if project.tag.rsplit('}', 1)[-1] != 'project':
            continue
        projects.add(tuple(project.findtext('{*}' + key) for key in ('groupId', 'artifactId', 'version')))
        for path in ('./{*}dependencies', './{*}dependencyManagement/{*}dependencies'):
            for dep in project.findall(path + '/{*}dependency'):
                name = dep.findtext('{*}groupId', '') + ':' + dep.findtext('{*}artifactId', '')
                if name in pins:
                    versions.setdefault(name, set()).add(dep.findtext('{*}version'))
        project.clear()

    # dependency:tree 的 appendOutput 为每个模块追加一个独立 JSON 对象。
    data = tree.read_text()
    decoder = json.JSONDecoder()
    offset = 0
    resolved = set()
    while offset < len(data):
        if data[offset].isspace():
            offset += 1
            continue
        module, offset = decoder.raw_decode(data, offset)
        resolved.add((module['groupId'], module['artifactId'], module['version']))
        pending = list(module.get('children', []))
        while pending:
            dep = pending.pop()
            name = dep['groupId'] + ':' + dep['artifactId']
            if name in pins:
                versions.setdefault(name, set()).add(dep['version'])
            pending.extend(dep.get('children', []))
    if not projects or projects != resolved:
        raise ValueError('候选生效模型和依赖树未覆盖相同的 reactor 模块')
    return versions


def check_patch(key, old, new):
    """不信任插件过滤结果，拒绝跨代、降级和预发布候选。"""
    if old == new or not old:
        return
    if '${' in old:
        raise ValueError(f'候选修改了无法解析的版本: {key}')
    pattern = r'(\d+)\.(\d+)(?:\.(\d+))?(.*)'
    previous = re.fullmatch(pattern, old)
    if not previous:
        return
    current = re.fullmatch(pattern, new or '')
    if (not current or previous.group(1, 2) != current.group(1, 2)
            or int(current[3] or 0) < int(previous[3] or 0) or re.fullmatch(PREVIEW, new)):
        raise ValueError(f'不兼容的升级候选: {key} {old} -> {new}')


def validate_updates(root, policy, before, evidence=None):
    """固定规则必须实际生效；排除组件和保护属性必须保持版本。"""
    after = declared_versions(root)
    pinned_property_dependencies = set()
    for pom in root.rglob('pom.xml'):
        if 'target' in pom.parts or '.git' in pom.parts:
            continue
        node = ET.parse(pom).getroot()
        ns = {'m': node.tag.split('}')[0][1:]}
        for index, dep in enumerate(node.findall('.//m:dependency', ns) + node.findall('.//m:parent', ns)):
            refs = re.findall(r'\$\{([^}]+)\}', dep.findtext('m:version', default='', namespaces=ns))
            if set(refs) & set(policy['fixed_properties']):
                coordinate = dep.findtext('m:groupId', default='', namespaces=ns) + ':' + dep.findtext('m:artifactId', default='', namespaces=ns)
                pinned_property_dependencies.add((str(pom.relative_to(root)), coordinate, index))
    for key, version in before.items():
        coordinate = key[1]
        if coordinate.startswith('#'):
            name = coordinate[1:]
            protected = (name in policy['exclude_properties'] or name == 'project.version') and name not in policy['fixed_properties']
        else:
            protected = key not in pinned_property_dependencies and coordinate not in policy['fixed_dependencies'] and any(
                fnmatch.fnmatchcase(coordinate, pattern) for pattern in policy['exclude'])
        if protected and after.get(key) != version:
            raise ValueError('排除版本被修改: ' + str(key))
        if (key not in pinned_property_dependencies and coordinate not in policy['fixed_dependencies']
                and coordinate.removeprefix('#') not in policy['fixed_properties']):
            check_patch(key, version, after.get(key))
    pins = policy['fixed_dependencies']
    for coordinate, version in pins.items():
        declared = [value for key, value in after.items() if key[1] == coordinate]
        actual = set(filter(None, declared))
        if evidence is not None:
            observed = evidence.get(coordinate, set())
            # EasyExcel 的父 POM 和可选子模块无需引入项目。族入口必须存在，
            # 同族固定值必须一致，任何显式、受管或传递版本冲突都拒绝。
            companion = coordinate in COMPANIONS and EASYEXCEL in pins
            if companion and pins[EASYEXCEL] != version:
                raise ValueError('EasyExcel 固定版本不一致: ' + coordinate)
            if companion and not observed and not declared:
                continue
            if not observed:
                raise ValueError('候选模型缺少固定依赖: ' + coordinate)
            actual.update(observed)
        if actual != {version}:
            raise ValueError('固定依赖未生效: ' + coordinate)
    for name, version in policy['fixed_properties'].items():
        actual = [value for key, value in after.items() if key[1] == '#' + name]
        if not actual or any(value != version for value in actual):
            raise ValueError('固定属性未生效: ' + name)


def materialize_inherited_properties(root, policy, effective):
    """将本仓库显式引用的外部父属性覆盖到根 POM，保留排除共享属性。"""
    defined, referenced, protected = set(), set(), set()
    for pom in root.rglob('pom.xml'):
        if 'target' in pom.parts or '.git' in pom.parts:
            continue
        node = ET.parse(pom).getroot()
        ns = {'m': node.tag.split('}')[0][1:]}
        for props in node.findall('.//m:properties', ns):
            defined.update(child.tag.split('}')[-1] for child in props)
        for dep in node.findall('.//m:dependency', ns):
            version = dep.findtext('m:version', default='', namespaces=ns)
            match = re.fullmatch(r'\$\{([\w.-]+)\}', version)
            if not match:
                continue
            name = match.group(1)
            coordinate = dep.findtext('m:groupId', default='', namespaces=ns) + ':' + dep.findtext('m:artifactId', default='', namespaces=ns)
            referenced.add(name)
            if any(fnmatch.fnmatchcase(coordinate, pattern) for pattern in policy['exclude']):
                protected.add(name)
    wanted = referenced - defined - protected
    wanted = {name for name in wanted if not name.startswith(('project.', 'pom.')) and not any(
        fnmatch.fnmatchcase(name, pattern) for pattern in policy['exclude_properties'])}
    if not wanted:
        return
    node = ET.parse(effective).getroot()
    ns = {'m': node.tag.split('}')[0][1:]}
    props = node.find('./m:properties', ns)
    values = {} if props is None else {child.tag.split('}')[-1]: child.text or '' for child in props}
    if wanted - set(values):
        raise ValueError('外部父属性无法解析: ' + ','.join(sorted(wanted - set(values))))
    from xml.sax.saxutils import escape
    additions = ''.join('        <' + name + '>' + escape(values[name]) + '</' + name + '>\n' for name in sorted(wanted))
    pom = root / 'pom.xml'
    text = pom.read_text()
    if ET.parse(pom).getroot().find('./m:properties', ns) is not None:
        if '</properties>' not in text:
            raise ValueError('不支持带 XML 前缀的 properties；请显式声明版本属性')
        text = text.replace('</properties>', '\n' + additions + '    </properties>', 1)
    else:
        if '</project>' not in text:
            raise ValueError('不支持带 XML 前缀的 project')
        text = text.replace('</project>', '    <properties>\n' + additions + '    </properties>\n</project>', 1)
    pom.write_text(text)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, required=True)
    parser.add_argument('--runtime', action='store_true', help='仅输出分支工具链配置')
    parser.add_argument('--policy', type=Path)
    parser.add_argument('--branch', default='')
    parser.add_argument('--reports', type=Path)
    args = parser.parse_args()
    if args.runtime:
        for key, value in runtime_config(args.root.resolve()).items():
            print(key + '=' + value)
        return 0
    if not args.policy or not args.reports or not args.branch:
        parser.error('--policy, --reports and --branch are required for a check')
    root, reports = args.root.resolve(), args.reports.resolve()
    reports.mkdir(parents=True, exist_ok=True)
    if not (root / 'pom.xml').exists():
        (reports / 'result.json').write_text(json.dumps({'branch': args.branch, 'status': 'not-applicable-no-maven-project', 'pr_ready': False}))
        print('该分支无根 POM，未执行 Maven 检查。')
        return 0
    policy = resolve_policy(json.loads(args.policy.read_text()), args.branch)
    property_patterns = list(policy['exclude_properties'])
    protected_properties(root, policy)
    (reports / 'policy.json').write_text(json.dumps(policy, indent=2))
    database = Path(os.environ['WEEKLY_ODC_DIR']) if 'WEEKLY_ODC_DIR' in os.environ else None
    statuses = {}
    maven = [*maven_command(root), '-B', '-ntp', '-U']
    if database is not None:
        import weekly_quarkus as weekly
        if os.getenv('NVD_API_KEY'):
            raise ValueError('Project builds must not receive the NVD key')
        maven.append('-Dmaven.repo.local=' + os.environ['DDD4J_QUARKUS_CI_REPO'])
        weekly.record_refresh(reports, database)
    elif os.getenv('GITHUB_ACTIONS') and args.branch in ('master', 'feature/3.3.x', 'feature/4.0.x'):
        raise ValueError('Weekly Quarkus verification requires a fresh database')

    def run(stage, command):
        scan = stage.endswith('-scan')
        inherited = root / 'target' / 'dependency-check'
        destination = reports / stage.removesuffix('-scan')
        if scan and (inherited.parent.is_symlink() or any(
                path.is_symlink() or contains_report(path) for path in (inherited, destination))):
            print(stage + ': stale-output', flush=True)
            statuses[stage] = 1
            return False
        log_path = reports / (stage + '.log')
        with log_path.open('w') as log:
            env = os.environ.copy()
            if stage == 'candidate-model':
                # Quarkus 3.3.x 的完整模型超过 150 MiB，单独为聚合过程预留堆。
                env['MAVEN_OPTS'] = (env.get('MAVEN_OPTS', '') + ' -Xmx4608m').strip()
            if not stage.endswith('-scan') and env.get('BUILD_JAVA_HOME'):
                env['JAVA_HOME'] = env['BUILD_JAVA_HOME']
            if env.get('JAVA_HOME'):
                env['PATH'] = str(Path(env['JAVA_HOME']) / 'bin') + os.pathsep + env.get('PATH', '')
            result = subprocess.run([*maven, *command], cwd=root, env=env, stdout=log, stderr=subprocess.STDOUT)
        code = result.returncode
        if code:
            print(stage + ': ' + failure_category(log_path), flush=True)
        if scan:
            try:
                if inherited.parent.is_symlink():
                    raise ValueError('报告父目录不能是符号链接')
                collect_reports(inherited, destination)
            except (ValueError, OSError):
                print(stage + ': invalid-report', flush=True)
                code = code or 1
        statuses[stage] = code
        print(stage + ': ' + ('通过' if code == 0 else '失败（见日志）'), flush=True)
        return code == 0

    build = ['install', '-DskipTests=false', '-Dmaven.test.skip=false', '-Dsurefire.skip=false', '-Ddependency-check.skip=true']

    def phase(name):
        command = scan_command(policy, reports / name, database)
        if database is not None:
            weekly.verify_phase(name, root, reports, database, maven, build, command, statuses)
        else:
            run(name + '-build', build)
            run(name + '-scan', command)

    phase('baseline')
    before = declared_versions(root)
    updated = run('effective-model', ['org.apache.maven.plugins:maven-help-plugin:3.5.1:effective-pom', '-N', '-Doutput=' + str(reports / 'effective-pom.xml')])
    if updated:
        try:
            materialize_inherited_properties(root, {**policy, 'exclude_properties': property_patterns}, reports / 'effective-pom.xml')
            # 外部父属性已解析，插件修改前记录这些属性的实际基线。
            for key, value in declared_versions(root).items():
                if key not in before or '${' in before[key]:
                    before[key] = value
            statuses['inherited-properties'] = 0
        except ValueError as error:
            (reports / 'inherited-properties.log').write_text(str(error))
            statuses['inherited-properties'] = 1
            updated = False
    for index, command in enumerate(update_commands(policy) if updated else []):
        if not run('update-' + str(index), command):
            updated = False
            break
    if updated:
        try:
            evidence = None
            if policy['fixed_dependencies']:
                with tempfile.TemporaryDirectory() as directory:
                    model = Path(directory) / 'effective.xml'
                    tree = Path(directory) / 'tree.json'
                    if not run('candidate-model', ['org.apache.maven.plugins:maven-help-plugin:3.5.1:effective-pom',
                                                   '-Doutput=' + str(model)]):
                        raise ValueError('生成候选生效模型失败')
                    if not run('candidate-tree', ['org.apache.maven.plugins:maven-dependency-plugin:3.8.1:tree',
                                                  '-DoutputType=json', '-DappendOutput=true', '-DoutputFile=' + str(tree)]):
                        raise ValueError('解析候选依赖树失败')
                    evidence = candidate_versions(model, tree, policy['fixed_dependencies'])
                    (reports / 'candidate-pins.json').write_text(json.dumps(
                        {name: list(values) for name, values in evidence.items()}, indent=2))
            validate_updates(root, policy, before, evidence)
            if database is not None:
                changes = weekly.upgrades(before, declared_versions(root))
                (reports / 'changes.json').write_text(json.dumps(changes, indent=2))
                print('Resolved version changes:', len(changes), flush=True)
            statuses['policy-validation'] = 0
        except (ValueError, OSError, ET.ParseError, KeyError, TypeError) as error:
            (reports / 'policy-validation.log').write_text(str(error))
            statuses['policy-validation'] = 1
            updated = False
    # 升级失败仍保留原依赖扫描证据，不将部分升级作为有效 PR。
    if updated:
        phase('updated')
    with (reports / 'dependencies.patch').open('w') as patch:
        subprocess.run(['git', 'diff', '--', '**/pom.xml', 'pom.xml'], cwd=root, stdout=patch, check=True)
    ready = updated and statuses.get('updated-build') == 0 and statuses.get('updated-scan') == 0
    if database is not None:
        try:
            weekly.require_success(statuses, len(update_commands(policy)))
        except ValueError:
            statuses['complete'] = 1
        ready = (ready and not any(code for stage, code in statuses.items() if stage.startswith('updated-'))
                 and all(statuses.get(stage) == 0 for stage in weekly.required_stages(len(update_commands(policy)))
                         if not stage.startswith('baseline-')))
    (reports / 'result.json').write_text(json.dumps({'branch': args.branch, 'stages': statuses, 'pr_ready': ready}, indent=2))
    if os.environ.get('GITHUB_OUTPUT'):
        with open(os.environ['GITHUB_OUTPUT'], 'a') as output:
            output.write('pr_ready=' + str(ready).lower() + '\n')
    # 原依赖有漏洞也保持失败状态，即使升级后的 PR 已可供合并。
    return int(any(statuses.values()))


if __name__ == '__main__':
    raise SystemExit(main())
