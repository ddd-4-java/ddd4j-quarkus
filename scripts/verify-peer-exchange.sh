#!/usr/bin/env bash
# 两个独立检出目录，分别使用已验证的隔离 Maven 仓库。只交换订单事件、测试许可证和公钥库。
set -euo pipefail
umask 077
if [[ $# != 4 ]]; then
  echo "用法  $0 <3.3.x 目录> <3.3.x Maven 仓库> <4.0.x 目录> <4.0.x Maven 仓库>" >&2
  exit 2
fi
: "${JAVA_HOME_17_X64:?}" "${JAVA_HOME_21_X64:?}"
tmp=$(mktemp -d "${TMPDIR:-/tmp}/ddd4j-peer.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT

exchange() (
  cd "$1"
  local line=$2 peer=$3 cache=$4 wrapper=./mvnw
  export JAVA_HOME="$JAVA_HOME_17_X64"
  if [[ $line == 40 ]]; then
    wrapper=./mvnw-quarkus
    export JAVA_HOME="$JAVA_HOME_21_X64"
  fi
  export PATH="$JAVA_HOME/bin:$PATH" DDD4J_QUARKUS_CI_REPO="$cache"
  unset DDD4J_TEST_LICENSE_EXPORT DDD4J_TEST_LICENSE_IMPORT
  local args=(-B -U -ntp "-Dmaven.repo.local=$cache" -DskipTests=false
              -pl :ddd4j-quarkus-extension-license,:ddd4j-quarkus-sample-cqrs -am
              -Dtest=LicenseEnabledEndToEndQuarkusTest,MaintenanceEventTest
              -Dsurefire.failIfNoSpecifiedTests=false)
  if [[ $5 == export ]]; then
    export DDD4J_TEST_LICENSE_EXPORT="$tmp/license-$line"
  else
    export DDD4J_TEST_LICENSE_IMPORT="$tmp/license-$peer"
    args+=("-Dparity.events=$tmp/wire-$peer")
  fi
  "$wrapper" "${args[@]}" clean test
  local cqrs=ddd4j-quarkus-samples/ddd4j-quarkus-sample-cqrs
  python3 -B scripts/verify-test-reports.py --reject-skipped \
      --require-test io.ddd4j.quarkus.auth.license.LicenseEnabledEndToEndQuarkusTest#licenseVerifyBeanInstallsAndVerifiesTheProfileLicense \
      --require-test io.ddd4j.quarkus.sample.cqrs.MaintenanceEventTest#exchangeOutboxAndReplayHistory \
      ddd4j-quarkus-extensions/ddd4j-quarkus-extension-license/target/surefire-reports "$cqrs/target/surefire-reports"
  if [[ $5 == export ]]; then
    test -s "$tmp/license-$line/license.lic"
    test -s "$tmp/license-$line/publicCerts.keystore"
    test ! -e "$tmp/license-$line/privateKeys.keystore"
    cp -R "$cqrs/target/wire" "$tmp/wire-$line"
  fi
)
for phase in export import; do
  exchange "$1" 33 40 "$2" "$phase"
  exchange "$3" 40 33 "$4" "$phase"
done
echo "Both maintenance lines verified peer licenses and replayed peer events"
