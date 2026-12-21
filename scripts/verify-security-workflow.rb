#!/usr/bin/env ruby
# frozen_string_literal: true

require 'open3'
require 'shellwords'
require 'yaml'

ROOT = File.expand_path('..', __dir__)
WORKFLOW_PATH = File.join(ROOT, '.github/workflows/security.yml')
ACTION_PATH = File.join(ROOT, '.github/actions/security-scan/action.yml')

def load_yaml(path)
  YAML.safe_load(File.read(path), aliases: true)
rescue Psych::SyntaxError => e
  abort("invalid YAML #{path}: #{e.message}")
end

def assert(condition, message)
  abort(message) unless condition
end

def external_uses(node, result = [])
  case node
  when Hash
    node.each do |key, value|
      result << value if key == 'uses' && value.is_a?(String) && !value.start_with?('./')
      external_uses(value, result)
    end
  when Array
    node.each { |value| external_uses(value, result) }
  end
  result
end

def values_for_key(node, searched_key, result = [])
  case node
  when Hash
    node.each do |key, value|
      result << value if key == searched_key
      values_for_key(value, searched_key, result)
    end
  when Array
    node.each { |value| values_for_key(value, searched_key, result) }
  end
  result
end

# The runner strips YAML indentation before passing composite steps to bash.
configure = load_yaml(File.join(ROOT, '.github/actions/configure-maven/action.yml'))
configure.dig('runs', 'steps').each do |step|
  next unless step['shell'] == 'bash'

  _, _, status = Open3.capture3('bash', '-n', stdin_data: step.fetch('run'))
  assert(status.success?, "invalid configure-maven shell step: #{step.fetch('name')}")
end

workflow = load_yaml(WORKFLOW_PATH)
triggers = workflow['on'] || workflow[true]
jobs = workflow.fetch('jobs')
contract = jobs.fetch('contract')
assert(contract.to_s.include?('python3 -B scripts/maintenance_parity.py'), 'required maintenance parity gate')
assert(triggers.key?('pull_request') && triggers.key?('push') && triggers.key?('workflow_dispatch') &&
       !triggers.key?('pull_request_target'), 'required unprivileged triggers')
assert(workflow['permissions'] == { 'contents' => 'read' }, 'read-only workflow default')
assert(contract['name'] == 'Security contract' && !contract.key?('if') &&
       !contract.key?('permissions') && !contract.key?('environment') &&
       !contract.to_s.match?(/secrets|\.\/\.github\/actions/) &&
       contract.to_s.include?('Privileged dependency scan deferred'), 'contract must always run without secrets')
dispatch = jobs.fetch('dispatch')
assert(!dispatch.key?('environment') && !dispatch.to_s.match?(/secrets\.|NVD_API_KEY|MAVEN_SETTINGS_XML/), 'controller isolation')
assert(triggers.fetch('schedule') == [{ 'cron' => '23 3 * * 1' }], 'weekly schedule')
assert(dispatch.dig('strategy', 'matrix', 'branch').sort == %w[feature/3.3.x feature/4.0.x] &&
       dispatch.dig('strategy', 'fail-fast') == false, 'both maintenance lines')
assert(dispatch['permissions'] == { 'actions' => 'write', 'contents' => 'read' } &&
       !dispatch.to_s.include?('checkout'), 'dispatch must not execute project code')
controller = "github.repository == 'ddd-4-java/ddd4j-quarkus' && github.ref == 'refs/heads/master' && github.ref_protected && (github.event_name == 'schedule' || github.event_name == 'workflow_dispatch')"
assert(dispatch['if'] == controller && dispatch['steps'].size == 1 && dispatch['steps'][0].key?('run'),
       'only protected master may dispatch without project code')
%w[.protected inputs.expected_sha GITHUB_SHA .tree.sha expected_sha workflow_run_id .head_sha .conclusion /artifacts scannedJars hashlib.sha256 security-manifest.json].each do |word|
  assert(dispatch.to_s.include?(word), "missing dispatch check #{word}")
end
assert(dispatch['needs'] == 'contract' && dispatch.to_s.include?('Forbidden Spring component'), 'dispatch boundary')

pom = File.join(ROOT, 'pom.xml')
action = load_yaml(ACTION_PATH)
four = File.read(pom).include?('<revision>4.0.x.')
assert(four, 'master and feature/4.0.x require the 4.0.x model')
line = '4.0.x'
guard = "github.repository == 'ddd-4-java/ddd4j-quarkus' && github.ref_protected && github.ref == 'refs/heads/feature/#{line}' && (github.event_name == 'workflow_dispatch' || github.event_name == 'push')"
assert(jobs.keys.sort == %w[authorize complete contract dispatch publish scan update], 'unexpected job')
authorize, update, scan, publish, complete = jobs.values_at('authorize', 'update', 'scan', 'publish', 'complete')
selection = "(github.event_name == 'workflow_dispatch' && github.ref != 'refs/heads/master') || (github.event_name == 'push' && github.ref == 'refs/heads/feature/4.0.x')"
assert(authorize['if'] == selection && complete['if'] == "always() && (#{selection})", 'scan routing')
assert(authorize['needs'] == 'contract' && authorize.to_s.include?(guard) &&
       authorize.to_s.include?('inputs.expected_sha') && authorize.to_s.include?('GITHUB_SHA'), 'SHA guard')
assert(update['if'] == guard && update['needs'] == 'authorize' && update['permissions'] == {} &&
       update['environment'] == 'ddd4j-security-scan' && !update.to_s.match?(/checkout|\.\/\.github|mvnw/),
       'database isolation')
assert(workflow.to_s.scan(/secrets\./).size == 2 && update.to_s.include?('secrets.NVD_API_KEY') &&
       scan.to_s.include?('secrets.MAVEN_SETTINGS_XML') && !action.to_s.match?(/nvd-api-key|NVD_API_KEY/),
       'one secret per job')
%w[dependency-check-maven:12.2.2:update-only -DnvdApiKeyEnvironmentVariable=NVD_API_KEY
   -DfailOnError=true -Ddependency-check.skip=false actions/cache/restore@ actions/cache/save@
   schema11 github].each do |word|
  assert(update.to_s.include?(word), "missing database requirement #{word}")
end
assert(scan['if'] == guard && scan['needs'] == 'update' && !scan.key?('permissions') &&
       scan.to_s.include?('fail-on-cache-miss') && scan.to_s.include?('needs.update.outputs.key') &&
       scan.to_s.include?('verify-security-reports.py') &&
       scan.fetch('steps').any? { |s| s.dig('with', 'if-no-files-found') == 'error' }, 'scan evidence')
assert(jobs.select { |_, j| j.to_s.include?('./.github/actions/security-scan') }.keys == ['scan'], 'scan caller')
assert(publish['needs'] == 'scan' && publish['if'].end_with?(guard) &&
       publish['permissions'] == { 'actions' => 'read', 'contents' => 'read', 'security-events' => 'write' } &&
       publish['steps'].all? { |s| s.fetch('uses').match?(%r{\A(actions/download-artifact|github/codeql-action/upload-sarif)@}) } &&
       publish['steps'].last.dig('with', 'wait-for-processing') == true &&
       publish.to_s.include?('dependency-check-report.sarif'), 'SARIF isolation')
assert(complete.fetch('needs').sort == %w[authorize contract publish scan update] &&
       complete['if'].include?('always()') && complete.fetch('steps').last.fetch('run').include?('all(.[]; .result == "success")'), 'completion')
commands = action.dig('runs', 'steps').map { |step| step['run'] }.compact
assert(commands.shift.strip == 'python3 -B ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py',
       'both Connector/J effective models must be verified before install')
assert(commands.delete_at(3).strip == 'python3 -B scripts/security_inventory.py', 'stage all Maven artifacts')
raw = Shellwords.split(commands.delete_at(3))
assert(raw.shift(3) == %w[python3 -B scripts/security_products.py], 'unfiltered product audit')
final = Shellwords.split(commands.last)
mapping = '-DsuppressionFile=$GITHUB_WORKSPACE/target/odc-product-mapping.xml'
assert(final.delete(mapping) && final.none? { |word| word.include?('suppression') }, 'reviewed mappings only')
assert(raw == final, 'same raw scan')
assert(commands.size == 4, 'expected install, two SBOMs and aggregate scan')
commands.each do |goal|
  assert(Shellwords.split(goal).first == './mvnw-quarkus', 'wrong Maven entrypoint')
end
assert(commands.first.include?('install') && commands.first.include?('-DskipTests=false'), 'reactor artifacts')
%w[runtime build-test].each_with_index do |scope, i|
  command = commands[i+1]
  assert(command.include?("target/sbom/#{scope}") && command.include?('cyclonedx-maven-plugin:2.9.2:makeAggregateBom') &&
         %w[Test Provided System].all? { |s| command.include?("-Dinclude#{s}Scope=#{i == 1}") }, "SBOM #{scope}")
end
%w[org.owasp:dependency-check-maven:12.2.2:aggregate -Ddependency-check.skip=false -DautoUpdate=false
   -DfailOnError=true -DfailBuildOnCVSS=7 -DskipTestScope=false -DskipProvidedScope=false
   -DskipSystemScope=false -DscanDirectory=target/security-inputs -Dformats=HTML,JSON,SARIF -Dodc.outputDirectory=].each do |word|
  assert(commands.last.split.include?(word) || (word.end_with?('=') && commands.last.include?(word)), "missing #{word}")
end
wrapper = File.read(File.join(ROOT, 'mvnw-quarkus'))
command = wrapper[/^exec (.*)\z/m, 1]
assert(command, 'missing Maven wrapper exec')
args = Shellwords.split(command.gsub(/\\\n/, ' '))
assert(args.first == '$REPOSITORY_ROOT/mvnw' && args.last == '$@', 'wrapper must forward Maven goals')
assert(args.each_cons(2).include?(['--install-settings', '$GLOBAL_SETTINGS']), 'installation settings')
assert(args.include?('-Dddd4j.maven.home=$MAVEN3_HOME'), 'Maven 3 home bridge')
assert(values_for_key([workflow, action], 'continue-on-error').empty?, 'cannot ignore failure')
values_for_key([workflow, action], 'if').each do |condition|
  assert(condition.to_s.strip != 'false', 'disabled step')
end
external_uses([workflow, action]).each do |uses|
  assert(uses.match?(/@[0-9a-f]{40}\z/), "pin external action #{uses}")
end
puts 'Security contract verified'
