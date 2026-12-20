# Contributing to ddd4j-quarkus

欢迎提交 Issue、测试用例和 Pull Request。本文对应 `feature/4.0.x`。跨维护线贡献前，请先查看[版本兼容矩阵](README.md#versions)和[两条维护线的能力与验收](docs/superpowers/specs/2026-12-20-maintenance-parity.md)。

## 仓库结构

| 模块 | 职责 |
| --- | --- |
| [dependencies](ddd4j-quarkus-dependencies) · [bom](ddd4j-quarkus-bom) · [parent](ddd4j-quarkus-parent) | 平台依赖、业务项目可导入的版本和构建插件 |
| [ddd](ddd4j-quarkus-ddd) · [cache](ddd4j-quarkus-cache) · [web](ddd4j-quarkus-web) | DDD、CQRS、缓存、请求上下文和 Web 集成 |
| [data](ddd4j-quarkus-data) | JPA、Panache、事件存储、数据权限、加密与审计 |
| [mq](ddd4j-quarkus-mq) | 消息核心、13 个 Broker 适配器和容器测试设施。RocketMQ 模块包含隔离日志实现 |
| [auth](ddd4j-quarkus-auth) | Sa-Token、Shiro、原生 JWT。每个应用只选一种，禁止引入 Spring 相关依赖 |
| [extensions](ddd4j-quarkus-extensions) | [许可证](ddd4j-quarkus-extensions/ddd4j-quarkus-extension-license)、[Testcontainers 传输](ddd4j-quarkus-extensions/ddd4j-quarkus-extension-testcontainers)、校验、Jackson、Excel 等 |
| [samples](ddd4j-quarkus-samples/README.md) | 26 个模块含 13 个独立应用，覆盖分层订单、MQ、五种持久化技术、CQRS 和三种认证方式 |

## 开发环境

- 编译和 CI 均使用 JDK 21。请用 `./mvnw-quarkus` 启动 Maven，保留 Quarkus 引导所需的 settings 和 profile 参数。
- 使用仓库的 `./mvnw-quarkus`（Maven 4.0.0-rc-6，Model 4.1.0）。依赖基线为 Quarkus 3.40.2.1 和 DDD4J `3.0.x.20260630-SNAPSHOT`。
- 准备 Git、Bash、Python 3、curl、jq 和可用的 Docker。容器测试需要拉取镜像并访问宿主机映射端口。

## 构建与测试

从仓库根目录执行。没有私有仓库账号时，按 [README 的公开源码流程](README.md)构建固定提交的上游快照，沿用该子 Shell 中的公开 settings 和临时 Maven 仓库。将示例命令的 `-pl :ddd4j-quarkus-sample-layered -am` 去掉即可执行全仓验证。

已配置只读快照仓库时，以下命令从空 Maven 本地仓库检查独立消费、BOM 仲裁、测试报告和启动日志。每次更换 JDK 都重新创建本地仓库，并在下一次 `clean` 前保留本轮报告。

```bash
(
  set -eo pipefail
  DDD4J_QUARKUS_CI_REPO="$(mktemp -d)"
  export DDD4J_QUARKUS_CI_REPO
  ./mvnw-quarkus -B -U -f .github/maven/ddd4j-remote-consumer/pom.xml \
    -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    -Dmaven.resolver.transport=wagon dependency:go-offline
  python3 -B -m unittest discover -s ddd4j-quarkus-dependencies/src/test/python -p 'test_*.py'
  python3 -B ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py
  python3 -B scripts/verify-project-standards.py
  ./mvnw-quarkus -B -U -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    clean verify -DskipTests=false 2>&1 | tee "$DDD4J_QUARKUS_CI_REPO/verify.log"
  python3 -B scripts/verify-quarkus-log.py --reject-settings-problems "$DDD4J_QUARKUS_CI_REPO/verify.log"
  python3 -B scripts/verify-test-reports.py --reject-skipped .
  python3 -B scripts/verify-project-standards.py --reports
)
```

验证运行包时保留完整构建的 `target` 目录。以下脚本依次检查 JWT 的两种运行模式、分层订单与三个 MQ 消费者、八个交易应用及 MySQL 重启读回。

```bash
python3 -B scripts/verify-jwt-runner.py
python3 -B ddd4j-quarkus-samples/scripts/verify-order-runners.py
python3 -B ddd4j-quarkus-samples/scripts/verify-trade-runners.py
```

日常定位可选取相关模块。以下命令假设本地 Maven 已配置快照仓库，MQ 以 Kafka 为例。

```bash
./mvnw-quarkus -B -U -pl ddd4j-quarkus-web -am test -DskipTests=false
./mvnw-quarkus -B -U -pl ddd4j-quarkus-extensions/ddd4j-quarkus-extension-license -am test -DskipTests=false
./mvnw-quarkus -B -U verify -DskipTests=false -pl ddd4j-quarkus-mq/ddd4j-quarkus-mq-kafka -am
```

Sa-Token 和 Shiro 的默认包包含交易功能。单独验证轻量认证时使用 `-Pauth-lite`，检查 `target/auth-lite` 中的独立制品和会话测试报告，完整命令见 [auth-production](.github/workflows/ci.yml)。

### 容器生命周期

- [MQ 容器测试模块](ddd4j-quarkus-mq/ddd4j-quarkus-mq-testcontainers)只管理它创建的容器。启动异常也要清理，清理失败时保留所有权，重试成功后才能创建替代容器。
- CI 禁止容器复用。测试不得强制 `withReuse(true)`，也不得依赖其他任务的容器或上次执行留下的数据。
- MQTT 持久化目录位于 `target/mqtt-persistence`。验证重复启动、启动失败和停止时的目录清理与系统属性恢复。

## 编码约定

1. **不复制主仓实现**：底层能力一律复用 `io.ddd4j:*`（ddd4j-core / cache / mq / auth / data / web-core），
   本仓库只写 Quarkus 适配层（CDI Producer / ConfigMapping / BuildStep / ExceptionMapper）。
2. **Quarkus 风格**：配置用 `@ConfigMapping`（替代 Spring `@ConfigurationProperties`），
   装配用 `@Produces @Singleton` + `@IfBuildProperty`（替代 Spring `@AutoConfiguration`），
   异常处理用 JAX-RS `ExceptionMapper`（替代 `@ControllerAdvice`）。
3. **日志**：使用 `org.jboss.logging.Logger`，占位符风格为 `infof("...%s", arg)`。
4. **测试**：每个 starter 至少 1 个 `@QuarkusTest`；涉及外部组件的用例走 Testcontainers 2.0.5
   fixture（复用 `ddd4j-quarkus-mq-testcontainers` / samples 中的模式）。
5. **版本**：新依赖必须进入 `ddd4j-quarkus-dependencies` 的 dependencyManagement，
   禁止在子模块写裸版本号；Quarkus 组件跟随 quarkus-bom，禁止覆盖版本。
6. **自有第三方坐标**：统一使用 `io.github.easy4j`。优先使用上游 BOM 已管理的版本。

## 提交规范

- 从 `feature/4.0.x` 创建主题分支，PR 指向同一维护线。跨版本修复请分别说明 JDK、构建入口、兼容性差异和回归结果。
- 提交信息参考 [Conventional Commits](https://www.conventionalcommits.org/)，如 `feat(mq): align QuarkusMQListenerRegistrar with MQClient.init contract`。
- 单个 PR 控制在 500 行以内，附复现步骤、实际测试统计和未覆盖的场景。

## CI

[主工作流](.github/workflows/ci.yml)保留 Enforcer、覆盖率与零跳过检查。公开 PR 通过[固定源码构建脚本](scripts/install-public-snapshots.sh)准备依赖。受保护的 `feature/4.0.x` 在推送或手动触发时通过 [configure-maven](.github/actions/configure-maven/action.yml) 使用只读 Maven 凭据，缺失凭据即失败。各 Maven 任务使用独立的空本地仓库。

| 任务 | 验收内容 |
| --- | --- |
| `workflow-lint` | actionlint、门禁脚本单测和 Java 源码约束 |
| `unit-and-contract` | JDK 21 全仓 `clean verify`、BOM 仲裁、具名测试、启动日志与 13 个应用的打包及运行检查 |
| `auth-production` | JDK 21 构建轻量认证包，检查包内容、大小、登录、授权、撤销、会话隔离和 Redis 行为 |
| `broker-integration` | 13 个独立任务，分别检查 Broker 具名用例并上传报告。任一失败保留失败状态，其他任务继续执行 |

从 Surefire 和 Failsafe XML 统计执行数、失败、错误和跳过数。检查具名用例时请使用工作流中对应任务的完整参数。TDMQ 的内存回退测试仅覆盖本地契约，腾讯云服务、Native 和 Dev Mode 需要单独验证。

[严格 Javadoc](.github/workflows/javadoc.yml)、[Security gate](.github/workflows/security.yml) 和[每周依赖维护](docs/weekly-dependencies.md)分别运行。PR 上的安全契约检查只验证规则。发布前还要核对受保护提交的[完整扫描](docs/superpowers/specs/2026-12-17-security-gate.md)、两份 SBOM 和报告发布结果。请勿在日志、Issue 或 PR 上传凭据或私有 Maven 配置。

### 历史验证记录

[P5-A 完成证据](docs/superpowers/specs/2026-09-08-quarkus-production-extension-convergence-design.md#9-p5-a-本地完成证据2026-09-09)和 [P5-B0 本地验证](docs/P5-B0-LOCAL-VERIFICATION.md)记录了 2026 年 9 月的测试范围、跳过原因和适用提交。当前变更须按上面的门禁重新验证。
