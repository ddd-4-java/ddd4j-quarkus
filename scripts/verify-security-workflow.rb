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
assert(triggers.key?('pull_request') && triggers.key?('push') && triggers.key?('workflow_dispatch') &&
       !triggers.key?('pull_request_target'), 'required unprivileged triggers')
assert(workflow['permissions'] == { 'contents' => 'read' }, 'read-only workflow default')
assert(contract['name'] == 'Security contract' && !contract.key?('if') &&
       !contract.key?('permissions') && !contract.key?('environment') &&
       !contract.to_s.match?(/secrets|\.\/\.github\/actions/) &&
       contract.to_s.include?('Privileged dependency scan deferred'), 'contract must always run without secrets')
# The default branch now builds Java too. Its workflow must only dispatch, never receive secrets.
dispatch = jobs.fetch('dispatch')
assert(jobs.keys.sort == %w[contract dispatch] && !workflow.to_s.include?('secrets.'), 'controller isolation')
assert(triggers.fetch('schedule') == [{ 'cron' => '23 3 * * 1' }], 'weekly schedule')
assert(dispatch.dig('strategy', 'matrix', 'branch').sort == %w[feature/3.3.x feature/4.0.x] &&
       dispatch.dig('strategy', 'fail-fast') == false, 'both maintenance lines')
assert(dispatch['permissions'] == { 'actions' => 'write', 'contents' => 'read' } &&
       !dispatch.to_s.include?('checkout'), 'dispatch must not execute project code')
%w[github.ref_protected refs/heads/master schedule workflow_dispatch].each do |word|
  assert(dispatch.fetch('if').include?(word), "missing dispatch condition #{word}")
end
%w[.protected expected_sha workflow_run_id .head_sha .conclusion /artifacts scannedJars hashlib.sha256 security-manifest.json].each do |word|
  assert(dispatch.to_s.include?(word), "missing dispatch check #{word}")
end
assert(dispatch['needs'] == 'contract' && dispatch.to_s.include?('Forbidden Spring component'), 'dispatch boundary')
action = load_yaml(ACTION_PATH)
four = File.read(File.join(ROOT, 'pom.xml')).include?('<revision>4.0.x.')
assert(four, 'master must carry the 4.0.x model')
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
  assert(Shellwords.split(goal).first == (four ? './mvnw-quarkus' : './mvnw'), 'wrong Maven entrypoint')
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
if four
  wrapper = File.read(File.join(ROOT, 'mvnw-quarkus'))
  command = wrapper[/^exec (.*)\z/m, 1]
  assert(command, 'missing Maven wrapper exec')
  args = Shellwords.split(command.gsub(/\\\n/, ' '))
  assert(args.first == '$REPOSITORY_ROOT/mvnw' && args.last == '$@', 'wrapper must forward Maven goals')
  assert(args.each_cons(2).include?(['--install-settings', '$GLOBAL_SETTINGS']), 'installation settings')
  assert(args.include?('-Dddd4j.maven.home=$MAVEN3_HOME'), 'Maven 3 home bridge')
else
  assert(!action.to_s.include?('ddd4j.maven.home'), 'Maven 3 contract')
end
assert(values_for_key([workflow, action], 'continue-on-error').empty?, 'cannot ignore failure')
values_for_key([workflow, action], 'if').each do |condition|
  assert(condition.to_s.strip != 'false', 'disabled step')
end
external_uses([workflow, action]).each do |uses|
  assert(uses.match?(/@[0-9a-f]{40}\z/), "pin external action #{uses}")
end
puts 'Security contract verified'
