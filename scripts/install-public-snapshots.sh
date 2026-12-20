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

source_archive easy-4-java/validation-api-extension 24382ed93cb860f70d3c57aeb0fd942f5516ceca validation
source_archive easy-4-java/jackson-extension 138c72f95c56017b0ce3ef24efdf6cdff3055aad jackson
source_archive easy-4-java/zxing-extension 51dd3710dc3664498c57a2b333aa7f578c8504bb zxing
source_archive easy-4-java/mybatis-enhance 0fdb0d32f8fdc1840e232414f92166b53bab1d6d mybatis
source_archive easy-4-java/mybatis-plus-enhance 7a097c048ec67a7e614ba0fb67bf4b0db5072cec plus
source_archive easy-4-java/shiro-extension 486dbb51f2a5707b39aa3fb88cb55b602cd35f66 shiro
source_archive ddd-4-java/ddd4j f57259a04b3857731e477051509565472440a49b ddd4j
# Historical source of the standalone DataScope and Validation modules for 2.0.x.
source_archive ddd-4-java/ddd4j 79e9a9abe1c92606d256d4ca92bfd54fdd9cb9e5 legacy

install_upstream validation/validation-datascope-api
install_upstream validation
install_upstream jackson
install_upstream zxing
install_upstream mybatis -pl :mybatis-enhance-extension -am
install_upstream plus -pl :mybatis-plus-enhance-extension -am
install_upstream shiro -pl :shiro-extension-core -am
modules=(
    bom dependencies parent runtime-quarkus web-quarkus cache ddd-rules-cola
    auth-satoken auth-shiro
    data-crypto data-event-store-panache data-external data-jpa data-logs data-mq-store-jpa
    data-mq-store-panache data-mybatis data-mybatisplus data-panache data-r2dbc
    extension-excel extension-license extension-monitor extension-qlexpress extension-qrcode
    mq-activemq mq-disruptor mq-kafka mq-mqtt mq-mqtt-mica mq-nats mq-ons mq-pulsar
    mq-rabbitmq mq-redis-stream mq-rocketmq mq-sqs mq-tdmq
)
projects=$(printf ':ddd4j-%s,' "${modules[@]}")
install_upstream ddd4j -pl "${projects%,}" -am
# Both historical POMs resolve their parent through ../pom.xml. Keep the current
# 2.0.x parent and dependency management without installing the old reactor.
for legacy_module in ddd4j-data/ddd4j-data-datascope ddd4j-extensions/ddd4j-extension-validation; do
    test ! -e "$root/ddd4j/$legacy_module"
    cp -R "$root/legacy/$legacy_module" "$root/ddd4j/$legacy_module"
    install_upstream "ddd4j/$legacy_module"
done
