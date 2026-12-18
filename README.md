# ddd4j-quarkus

默认分支包含合入的 4.0.x 代码，使用 JDK 21 和 mvnw-quarkus。JDK 17 用户请选择 feature/3.3.x。
master 构建使用固定的公共源码依赖。Security gate 定时或手动调度两条受保护的维护线，逐条核对提交、扫描结果和报告摘要。


Quarkus 轨道的 ddd4j 平台，与 `ddd4j-boot` 对称， **不继承 Spring Boot**。

本仓定位为 Quarkus 的 **深度适配聚合层**：

- `io.ddd4j:ddd4j-runtime-quarkus` 负责主仓中的通用 Quarkus 运行时绑定底座
- `ddd4j-quarkus-ddd/...` 保留 Quarkus 轨道的聚合入口、依赖编排与深度整合语义，核心运行时已收敛到
  `io.ddd4j:ddd4j-runtime-quarkus`
- 不再按“逐步删空模块”的方式演进，而是对齐 `ddd4j-boot` 的整体结构

## 模块

| 模块                               | 说明                                                                    |
|------------------------------------|-------------------------------------------------------------------------|
| `ddd4j-quarkus-dependencies`       | `quarkus-bom` + `ddd4j-platform-dependencies`                           |
| `ddd4j-quarkus-bom`                | Quarkus 模块版本                                                        |
| `ddd4j-quarkus-parent`             | 业务 parent（插件、Jakarta 基础依赖）                                   |
| `io.ddd4j:ddd4j-runtime-quarkus`   | 主仓通用 Quarkus 运行时绑定底座（注解、CDI、CQRS、EventStore 通用能力） |
| `ddd4j-quarkus-ddd`                | Quarkus DDD 深度适配聚合                                                |
| `ddd4j-quarkus-data/cache/auth/mq` | Quarkus 轨业务域深度适配聚合，对齐 boot 的领域模块边界                  |
| `ddd4j-quarkus-extensions`         | Quarkus 轨跨领域扩展聚合，对齐 boot extensions 中已有底座的扩展模块     |

## 从商品交易开始

[Quarkus 示例指南](ddd4j-quarkus-samples/README.md)包含 13 个共享模块和 12 个独立应用。[分层订单和 MQ 实战](ddd4j-quarkus-samples/ORDERS.md) 提供内存、Panache/H2、Disruptor、Kafka 与 RabbitMQ 启动和验收命令。另有八个独立交易应用。普通交易、CQRS、Sa-Token 和 Shiro 使用 Panache。另有 [JPA、MyBatis、MyBatis-Plus 和 R2DBC 的 MySQL 实战](ddd4j-quarkus-samples/STORES.md)。可以从 [HTTP 请求与期望结果](ddd4j-quarkus-samples/TRADE.md)开始，沿应用服务追到 Panache 行仓储、JTA 回滚和 Outbox 记录。

## JVM 回归检查

全仓 CI 要求测试报告零跳过，并检查 Security 的 CDI 注册、Mica MQTT 与 ONS 的订单事件收发、
R2DBC 的 Netty 原生 DNS 库。下文的 P5-A 跳过记录仅描述 2026 年 9 月的历史构建。

R2DBC 应用携带 Intel 与 Apple Silicon 的 macOS DNS 库。macOS 测试还会检查 Netty 实际选用的解析器。
JaCoCo 在测试 JVM 中仅对 JSqlParser 生成的超大词法分析器类省略探针，项目代码及覆盖率检查保持原范围。
通过 `scripts/verify-quarkus-log.py` 检查构建日志中的插桩失败和 DNS 加载回退。

ONS 测试使用正式 SDK、本地 gRPC v1 测试端点和容器中的 RocketMQ。它验证消息进入代理、订单回调和消费确认。
托管 ONS 的接入鉴权、权限、配额和可用性需要在相应环境中单独验收。

## P5-A 发布依赖与本地构建

`feature/4.0.x` 使用已发布的 ddd4j snapshot。先配置本机 Maven settings 中的
`2624322-snapshot-3EoOv3` 服务器凭据，再验证一个全新的 Maven 仓库：

```bash
P5A_REMOTE_REPO="$(mktemp -d /tmp/ddd4j-p5a-remote.XXXXXX)"
./mvnw -B -U -f .github/maven/ddd4j-remote-consumer/pom.xml \
  -Dmaven.repo.local="$P5A_REMOTE_REPO" \
  -Dmaven.resolver.transport=wagon dependency:go-offline
export DDD4J_QUARKUS_CI_REPO="$P5A_REMOTE_REPO"
python3 -B ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py
./mvnw-quarkus -B -U -Dmaven.repo.local="$P5A_REMOTE_REPO" clean verify -DskipTests=false
```

以上命令在同一个新仓库中验证快照依赖、两份有效模型和完整构建。
Quarkus 3.40.2.1 继续作为运行平台。基准检查仅生成有效 POM，核对平台原有的 Connector/J 26.7.0。
实际构建只接受 26.10.0。校验器只读取 Quarkus 4.0.2.1 BOM 中的驱动版本，不导入其依赖。
两份官方 POM 和驱动 JAR 都有独立的 SHA-256 校验。升级时需同步复核指纹、周维护策略和 Enforcer 规则。

PR 不使用 Maven 私有配置。[公开依赖构建脚本](scripts/install-public-snapshots.sh) 从固定提交构建
Easy4J 和 DDD4J 的快照依赖。其中独立的 DataScope 使用上游移除该模块前的版本。
脚本只为外部依赖生成构件，项目本身继续运行完整验证。合并后的受保护构建重新下载已发布快照并执行安全扫描。

| P5-A 项目                           | 已核对值                   |
|-------------------------------------|----------------------------|
| ddd4j-quarkus revision              | `4.0.x.20260630-SNAPSHOT`  |
| ddd4j                               | `3.0.x.20260630-SNAPSHOT`  |
| Quarkus BOM/plugin / Testcontainers | `3.40.2.1` / `2.0.5`         |
| Java / Maven                        | `21.0.12.1` / `4.0.0-rc-6` |
| Maven Model / 聚合                  | `4.1.0` / `modules/module` |

2026-09-09 P5-A 本地门禁：新空仓远端 `dependency:go-offline` 成功；Web 4 tests、
License 3 tests 均零失败/错误/跳过；`clean verify` 的 62/62 模块成功。
最终 XML 为 47 个 Surefire suites、141 tests、0 failures、0 errors、3 skipped，
没有 Failsafe suite。跳过项分别为 MQTT-Mica 的 macOS arm64 限制、ONS 商业协议缺少镜像、
Security
模块废弃，具体类与原因见 [P5-A 完成证据](docs/superpowers/specs/2026-09-08-quarkus-production-extension-convergence-design.md#9-p5-a-本地完成证据2026-09-09)。

上述为历史 P5-A 本地证据；P5-B–E 待实施。本轮未执行 push/deploy，也没有本轮 GitHub Actions
运行证据；上游模型、settings 解析和测试配置警告仍存在。该结果不等于生产扩展、Native、
Dev Mode、3.3.x 或云服务已验收。

## P5-B0 Testcontainers 本地验证（2026-09-10）

`fce0e1e` 的 Java 21 / Maven 4 完整本地门禁通过：61/61 模块、61 suites /
228 tests / 0 failures / 0 errors / 3 skips；3.3.x `91ceb9b` 在 Java 17/21 下
各为 61 suites / 224 tests / 0 failures / 0 errors / 3 skips。
源码 reactor 与测试 classpath 的 Testcontainers 全为 `2.0.5`；Easy4J Jackson/ZXing
均从 ddd4j 3.0.x BOM 取得版本。双分支 13 broker 比较、skip 原因和原始证据见
[P5-B0 本地验证](docs/P5-B0-LOCAL-VERIFICATION.md)。本地还验证了 BOM 52 个叶子、
[Sa-Token 与 Shiro 双模式运行包](ddd4j-quarkus-samples/README.md#认证应用的两种构建方式)、NATS、严格 Javadoc、security 代码门禁与 Quarkus 配置 warning=0。
目标 HEAD 的 CI、发布和发布后空缓存消费仍待执行；不能将本地通过视为 P5-B0
整体完成或生产就绪。

## 构建约定：为何用 `<modules>` 而非 Maven 4 的 `<subprojects>`

feature/4.0.x 使用 Maven 4（modelVersion 4.1.0），但聚合语法刻意保留 `<modules>`：
Quarkus 3.38.x 的 WorkspaceLoader 内嵌 Maven 3.9.9 的 `MavenXpp3Reader`，解析
`<subprojects>` 时报 `Unrecognised tag`，导致 **所有 `@QuarkusTest` 无法引导**。
`<modules>` 是 Maven 3 / Maven 4 / Quarkus 测试引导的兼容交集（Maven 4 仍完整支持）。
Maven 4 `<subprojects>` 仍为上游阻塞，必须等 WorkspaceLoader 支持并重新通过测试后迁移；
不能仅凭 Quarkus 版本号推定兼容。历史复现包括 2026-09-07 的 `999-SNAPSHOT`，
实证记录见 commit `274ee01`。

feature/3.3.x 对应 ddd4j 2.0.x 线，本就是 Maven 3 + modelVersion 4.0.0 + `<modules>`，不受影响。

## CI 前置条件：`MAVEN_SETTINGS_XML` 组织 secret

GitHub Actions 依赖 **ddd-4-java 组织级 secret** 解析 Aliyun 私有仓 SNAPSHOT：

1. org → Settings → Secrets and variables → Actions → New organization secret
2. Name：`MAVEN_SETTINGS_XML`；Value： **base64 编码**的 settings.xml（须含 `2624322-snapshot-3EoOv3` 服务器凭据）
3. 本地生成：`base64 -i ~/.m2/settings.xml | pbcopy`（macOS）

secret 缺失时 CI **直接失败**（fail-fast）并输出修复指引，不再降级为警告继续跑。

当前 `configure-maven` action 先在临时文件验证 settings，再以 `0600` 权限原子替换；
两个 Maven job 都从新空仓解析已发布 ddd4j。CI 已移除 ddd4j 源码安装和源码改写步骤，
workflow-lint 实际调用 actionlint。这里描述的是已提交的 CI 设计，远端运行结果需另行验证。

## 每周依赖维护

每周全分支依赖维护（固定版本、排除配置与启用步骤）见
[依赖维护说明](docs/DEPENDENCY-MAINTENANCE.md)。默认每周一北京时间 10:17 检查，
通过更新 PR 追踪最新稳定版本；需合入默认分支并配置 `RENOVATE_TOKEN` 后启用。

## 业务项目 parent

```xml
<parent>
  <groupId>io.ddd4j.quarkus</groupId>
  <artifactId>ddd4j-quarkus-parent</artifactId>
  <version>4.0.x.20260630-SNAPSHOT</version>
</parent>
```

## 用户身份认证

每个应用只引入一个身份适配器。Sa-Token 与 Shiro 提供会话管理，[原生 JWT 示例](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md)演示 Bearer 验签与订单授权。
本维护线已移除 Spring Security 适配器。许可证校验改用 ddd4j-quarkus-extension-license，Java 包名和配置保持兼容。
