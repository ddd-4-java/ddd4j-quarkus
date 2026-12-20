# Maven 4 / Quarkus settings 兼容说明

`feature/4.0.x` 使用 Maven Model 4.1.0 和 Maven 4 wrapper，同时保留
`<modules>` 聚合器。Quarkus 3.40.2.1 的 bootstrap resolver 仍通过 Maven 3
settings reader 读取 Maven 4 安装目录下的全局 `conf/settings.xml`，无法识别
Maven 4 新增的顶层 `<repositories>`，因而会为每次 Quarkus 测试启动输出
`Settings problem encountered`。

Unix/macOS 使用 `./mvnw-quarkus`，Windows 使用 `mvnw-quarkus.cmd`。
两个仓库级入口会解析自身所在的仓库绝对路径，通过 Maven 4 的 `--install-settings`
参数显式传入仓库内最小 Maven 3 兼容 global settings，并用
`-Dddd4j.maven.home` 将其 Maven home 传入 Surefire/Failsafe
测试进程。绝对路径是必要的：Quarkus
测试可能从嵌套模块目录启动，相对路径会回退到 Maven 4 内置 settings。
该文件不包含仓库、镜像、服务器或凭据，也不会替代用户级
`~/.m2/settings.xml`。[GitHub Actions](../.github/actions/configure-maven/action.yml) 为受保护维护线的构建写入只读 `MAVEN_SETTINGS_XML`，公开 PR 使用仓库内的[公开配置](../.github/maven/public-settings.xml)。

这是 Quarkus 3.40.2.1 Maven 4 前瞻适配的临时兼容层，不代表上游已完整支持
Maven 4 settings 模型。上游 resolver 能直接解析 Maven 4 global settings 后，
应删除 CI/wrapper 命令中的 `--install-settings` 参数和本兼容文件，并重新执行空缓存消费、
完整测试和 CI 门禁。

## 构建日志验收

全仓、轻量认证和 MQ 矩阵均需合并检查标准输出和标准错误。
Maven 4 弃用安装级设置旧参数的告警、Quarkus 读取 settings 失败以及
JVM 无法识别 `--add-opens` 目标模块时，CI 均应失败。
MQ 测试通过 Surefire 的 classpath 加载 Testcontainers 和 Pulsar，
沿用父 POM 的 JaCoCo 配置，保留容器等待策略和反射断言。

## 标准命令

Unix/macOS 本地验证。请先配置只读快照仓库并启动 Docker。

```bash
(
  set -eo pipefail
  repo="$(mktemp -d)"
  ./mvnw-quarkus -B -U -Dmaven.repo.local="$repo" clean verify -DskipTests=false 2>&1 | tee "$repo/quarkus-verify.log"
  python3 -B scripts/verify-quarkus-log.py --reject-settings-problems "$repo/quarkus-verify.log"
  python3 -B scripts/verify-test-reports.py --reject-skipped .
)
```

Windows 本地验证：

```bat
mvnw-quarkus.cmd -B clean verify -DskipTests=false
```

完整的[贡献与验收流程](../CONTRIBUTING.md)还包括 BOM 校验、具名测试和应用运行检查。发布须单独授权并满足现有门禁，CI 的只读凭据仅用于下载。
