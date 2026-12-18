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

source_archive easy-4-java/validation-api-extension ae4ba8ec1bb0c2bbaec6087ee0dcf6c92f6543aa validation
source_archive easy-4-java/jackson-extension 02c280094e499987070951c4e1b7e09b7aa2f06d jackson
source_archive easy-4-java/zxing-extension ca991c253f7d33ed56be11c4f734305ba48f3781 zxing
source_archive easy-4-java/mybatis-enhance c90c25cd3e8c1f37d455058e50e8a6572b7981ff mybatis
source_archive easy-4-java/mybatis-plus-enhance c0dd5cdc0138f961adf9f465a9f7d608c8a01b00 plus
source_archive easy-4-java/shiro-extension a7cd60126976a4d7532e1a680570e7ce3741180c shiro
source_archive ddd-4-java/ddd4j 07d5647d20ad20aaaa4a84666d4484f62f2d1760 ddd4j
# Last revision before the standalone DataScope module was removed from the upstream reactor.
source_archive ddd-4-java/ddd4j 8e499d2e685076673518e6cf9c4346e4a080fa3a legacy

install_upstream validation/validation-datascope-api
install_upstream validation
install_upstream jackson
install_upstream zxing
install_upstream mybatis -pl :mybatis-enhance-extension -am
install_upstream plus -pl :mybatis-plus-enhance-extension -am
install_upstream shiro -pl :shiro-extension-core -am
modules=(
    bom dependencies parent runtime-quarkus web-quarkus cache ddd-rules-cola
    auth-satoken auth-security auth-shiro
    data-crypto data-event-store-panache data-external data-jpa data-logs data-mq-store-jpa
    data-mq-store-panache data-mybatis data-mybatisplus data-panache data-r2dbc
    extension-excel extension-license extension-monitor extension-qlexpress extension-qrcode
    mq-activemq mq-disruptor mq-kafka mq-mqtt mq-mqtt-mica mq-nats mq-ons mq-pulsar
    mq-rabbitmq mq-redis-stream mq-rocketmq mq-sqs mq-tdmq
)
projects=$(printf ':ddd4j-%s,' "${modules[@]}")
install_upstream ddd4j -pl "${projects%,}" -am
# Build this module alone against the same parent as the rest of the dependencies.
mkdir "$root/datascope"
cp -R "$root/legacy/ddd4j-data/ddd4j-data-datascope/." "$root/datascope/"
install_upstream datascope
