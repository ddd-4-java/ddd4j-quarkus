#!/usr/bin/env bash
# 只启动已有产物，不能在指定模式缺包时回退到另一种登录协议。
set -euo pipefail
if [[ $# != 2 || ! $1 =~ ^(satoken|shiro)$ || ! $2 =~ ^(trade|lite)$ ]]; then
  echo "用法  $0 {satoken|shiro} {trade|lite}" >&2
  exit 2
fi
samples=$(cd "$(dirname "$0")/.." && pwd)
target="$samples/ddd4j-quarkus-sample-$1/target"
jar="$target/quarkus-app/quarkus-run.jar"
if [[ $2 == lite ]]; then
  runners=("$target"/auth-lite/*-runner.jar)
  if [[ ${#runners[@]} != 1 ]]; then
    echo "轻量运行包不唯一，请用 -Pauth-lite -Dddd4j.auth.lite=true clean verify 重新构建" >&2
    exit 1
  fi
  jar=${runners[0]}
fi
if [[ ! -f $jar ]]; then
  echo "找不到 $1 的 $2 运行包，请按示例 README 构建该模式" >&2
  exit 1
fi
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -Dquarkus.http.host=127.0.0.1 -jar "$jar"
