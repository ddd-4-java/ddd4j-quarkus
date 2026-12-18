#!/usr/bin/env bash
# Only for unprivileged builds. Compile public upstream dependencies in this job's empty repository.
set -euo pipefail
: "${RUNNER_TEMP:?}" "${DDD4J_QUARKUS_CI_REPO:?}"
test -z "${MAVEN_SETTINGS_XML:-}"
test ! -e "$DDD4J_QUARKUS_CI_REPO/io/ddd4j"
root=$(mktemp -d "$RUNNER_TEMP/ddd4j-public.XXXXXXXX")
trap 'rm -rf "$root"' EXIT

source_archive() {
    local repo=$1 revision=$2 name=$3
    [[ $revision =~ ^[0-9a-f]{40}$ ]]
    curl -fsSL --retry 3 --retry-all-errors --connect-timeout 30 \
        "https://codeload.github.com/$repo/tar.gz/$revision" -o "$root/$name.tar.gz"
    gzip -d "$root/$name.tar.gz"
    test "$(git get-tar-commit-id < "$root/$name.tar")" = "$revision"
    mkdir "$root/$name"
    tar -xf "$root/$name.tar" --strip-components=1 -C "$root/$name"
}

# Only produce external dependency JARs and consumer POMs. Never apply these flags to ddd4j-quarkus.
install_upstream() {
    local project=$1
    shift
    ./mvnw -B -U -ntp -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
        -f "$root/$project/pom.xml" "$@" -Dmaven.test.skip=true install
}

source_archive easy-4-java/zxing-extension 51dd3710dc3664498c57a2b333aa7f578c8504bb zxing
source_archive easy-4-java/shiro-extension 486dbb51f2a5707b39aa3fb88cb55b602cd35f66 shiro
# Pin the upstream 2.0.x reactor that still contains both DataScope and Validation.
source_archive ddd-4-java/ddd4j 79e9a9abe1c92606d256d4ca92bfd54fdd9cb9e5 ddd4j

# The historical logging module depends on Spring MVC. Compile the decoupled module instead.
source_archive ddd-4-java/ddd4j f57259a04b3857731e477051509565472440a49b current

install_upstream zxing
install_upstream shiro -pl :shiro-extension-core -am
modules=(
    bom dependencies parent runtime-quarkus web-quarkus cache auth-satoken
    data-crypto data-datascope data-external data-jpa extension-validation
    extension-excel extension-license extension-monitor extension-qlexpress extension-qrcode
    mq-activemq mq-disruptor mq-kafka mq-mqtt mq-mqtt-mica mq-nats mq-ons mq-pulsar
    mq-rabbitmq mq-redis-stream mq-rocketmq mq-sqs mq-tdmq
)
projects=$(printf ':ddd4j-%s,' "${modules[@]}")
install_upstream ddd4j -pl "${projects%,}" -am
install_upstream current/ddd4j-data/ddd4j-data-logs
# This POM excludes the legacy Jakarta-classified 2.x jars from shiro-extension-core.
install_upstream current/ddd4j-auth/ddd4j-auth-shiro
