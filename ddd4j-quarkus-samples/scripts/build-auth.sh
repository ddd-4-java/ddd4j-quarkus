#!/usr/bin/env bash
# 从仓库内外使用相同的命令，保留每条维护线自己的 Maven 模型。
set -euo pipefail
if [[ $# != 2 || ! $1 =~ ^(satoken|shiro)$ || ! $2 =~ ^(trade|lite)$ ]]; then
  echo "用法  $0 {satoken|shiro} {trade|lite}" >&2
  exit 2
fi
cd "$(dirname "$0")/../.."
wrapper=./mvnw
if [[ -x ./mvnw-quarkus ]]; then
  wrapper=./mvnw-quarkus
fi
args=(-B -U -ntp -DskipTests=false -pl ":ddd4j-quarkus-sample-$1" -am)
if [[ -n "${DDD4J_QUARKUS_CI_REPO:-}" ]]; then
  args+=("-Dmaven.repo.local=$DDD4J_QUARKUS_CI_REPO")
fi
if [[ $2 == lite ]]; then
  args+=(-Pauth-lite -Dddd4j.auth.lite=true)
fi
exec "$wrapper" "${args[@]}" clean verify
