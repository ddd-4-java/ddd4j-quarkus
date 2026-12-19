# ddd4j-quarkus

Quarkus 轨道的 ddd4j 平台，与 `ddd4j-boot` 对称， **不继承 Spring Boot**。

本仓定位为 Quarkus 的 **深度适配聚合层**：

- `io.ddd4j:ddd4j-runtime-quarkus` 负责主仓中的通用 Quarkus 运行时绑定底座
- `ddd4j-quarkus-ddd/...` 保留 Quarkus 轨道的聚合入口、依赖编排与深度整合语义，核心运行时已收敛到
  `io.ddd4j:ddd4j-runtime-quarkus`
- 不再按“逐步删空模块”的方式演进，而是对齐 `ddd4j-boot` 的整体结构

## 模块

| 模块                               | 说明                                                                    |
|------------------------------------|-------------------------------------------------------------------------|
| `ddd4j-quarkus-dependencies`       | `quarkus-bom` + `ddd4j-dependencies`                                    |
| `ddd4j-quarkus-bom`                | Quarkus 模块版本                                                        |
| `ddd4j-quarkus-parent`             | 业务 parent（插件、Jakarta 基础依赖）                                   |
| `io.ddd4j:ddd4j-runtime-quarkus`   | 主仓通用 Quarkus 运行时绑定底座（注解、CDI、CQRS、EventStore 通用能力） |
| `ddd4j-quarkus-ddd`                | Quarkus DDD 深度适配聚合                                                |
| `ddd4j-quarkus-data/cache/auth/mq` | Quarkus 轨业务域深度适配聚合，对齐 boot 的领域模块边界                  |
| `ddd4j-quarkus-extensions`         | Quarkus 轨跨领域扩展聚合，对齐 boot extensions 中已有底座的扩展模块     |

## feature/3.3.x 构建基线

本线使用 `ddd4j 2.0.x.20260630-SNAPSHOT`、本仓 revision `3.3.x.20260630-SNAPSHOT`、Quarkus runtime/BOM/plugin `3.40.2.1`
。Java 17 为基线、21 为兼容验证；Maven wrapper 为 `3.8.1`，Model `4.0.0`，聚合保持 `<modules>`。

```bash
P5A_CONSUMER_REPO="$(mktemp -d /tmp/ddd4j-quarkus-consumer.XXXXXX)"
./mvnw -B -U -f .github/maven/ddd4j-remote-consumer/pom.xml \
  -Dmaven.repo.local="$P5A_CONSUMER_REPO" \
  -Dmaven.resolver.transport=wagon dependency:go-offline
./mvnw -B clean verify -Denforcer.skip=true
```

Maven settings 必须能访问已发布 ddd4j 快照仓库；消费者直接解析已发布制品。`-Denforcer.skip=true` 表示本阶段未验收
Enforcer。详细运行结果与限制见 [P5-A 能力证据](docs/CAPABILITY-ALIGNMENT.md)。

2026-09-09 `feature/3.3.x P5-A 本地完成`。已验证代码提交 `597a5b7` 的 Java 17/21 `clean verify -Denforcer.skip=true` 均为
62/62 模块成功，各 53 suites、186 tests、0 failures、0 errors、11 skipped；完整日志、skip 原因和历史修复见能力证据。GitHub-hosted
Actions、Enforcer、push/deploy、Native、Dev Mode、云服务、P5-B–E 与 master 不属于本次本地完成声明。

自有第三方组件统一使用 `io.github.easy4j`；源码、POM、注释和文档均不得保留退役发布组引用。版本优先沿用 ddd4j BOM
管理，不在叶模块重复固定。

已闭环的审查修正补强了 Web 清理前绑定及 License 部分材料/false 签发清理证据，并更正 CI/BOM 注释。受影响模块的 Java 17/21
clean test 均通过：Web 4 tests、License 5 tests，共 4 suites / 9 tests，failures/errors/skipped 均为 0；随后已由上述已验证提交的双
JDK 全量门禁覆盖。

## 3.3.x 消息往返与零跳过验收

准备好 Docker 和可解析本线 DDD4J 快照的 Maven 设置，在项目根目录执行以下命令。
每次使用独立空仓库，保持测试开启。构建成功后还要验证报告，防止部分测试被跳过。

```bash
repo="$(mktemp -d)" &&
./mvnw -B -U -Dmaven.repo.local="$repo" clean verify -DskipTests=false &&
python3 scripts/verify-test-reports.py --reject-skipped \
  --require-test io.ddd4j.quarkus.mq.mqttmica.MicaMqttQuarkusIntegrationTest#shouldPublishAndConsumeOrderCreatedEventEndToEnd \
  --require-test io.ddd4j.quarkus.mq.mqttmica.MicaMqttContainerClientIntegrationTest#shouldPublishAndConsumeEventThroughRealMicaMqttContainer \
  --require-test io.ddd4j.quarkus.mq.ons.OnsQuarkusIntegrationTest#shouldPublishAndConsumeOrderCreatedEventEndToEnd .
```

Mica MQTT 在 macOS ARM64 和 Linux 上都通过 Mosquitto 验证 CDI 和手动装配的客户端。
ONS 使用真实 SDK、本机 TLS/gRPC v1 测试端点和容器内的 RocketMQ，验证订单收发及 ACK 后的服务端消费位点。
本地测试使用临时凭据，阿里云的账号、权限和商业服务可用性仍需在授权环境单独验证。

## P5-B0 Testcontainers 本地验证（2026-09-10）

`feature/3.3.x` 的 `91ceb9b` 已完成 Java 17/21 本地全量门禁：各 61/61 模块成功、
61 suites / 224 tests / 0 failures / 0 errors / 3 skips；4.0.x `fce0e1e` 为
61 suites / 228 tests / 0 failures / 0 errors / 3 skips。Testcontainers 源码依赖树和
实际测试 classpath 均为 `2.0.5`；13 broker 的镜像、readiness、往返与 skip 边界见
[双分支本地验证证据](docs/P5-B0-LOCAL-VERIFICATION.md)。这些结果覆盖此前迁移与 Snowflake 修复，
并包含 BOM 52 叶、auth runner、NATS、严格 Javadoc、security 代码和配置 warning
门禁；仍不代表目标提交的 GitHub Actions、Maven 发布或发布后空缓存消费完成，
也不构成生产就绪声明。

## CI 前置条件：`MAVEN_SETTINGS_XML` 组织 secret

GitHub Actions 依赖 **ddd-4-java 组织级 secret** 解析 Aliyun 私有仓 SNAPSHOT：

1. org → Settings → Secrets and variables → Actions → New organization secret
2. Name：`MAVEN_SETTINGS_XML`；Value： **base64 编码**的 settings.xml（须含 `2624322-snapshot-3EoOv3` 服务器凭据）
3. 本地生成：`base64 -i ~/.m2/settings.xml | pbcopy`（macOS）

secret 缺失时 CI **直接失败**（fail-fast）并输出修复指引，不再降级为警告继续跑。

## 业务项目 parent

```xml
<parent>
  <groupId>io.ddd4j.quarkus</groupId>
  <artifactId>ddd4j-quarkus-parent</artifactId>
  <version>3.3.x.20260630-SNAPSHOT</version>
</parent>
```

旧组件库 Quarkus 服务：`legacy-quarkus-parent` → `ddd4j-quarkus-parent`。

## 用户身份认证

每个应用只引入一个身份适配器。Sa-Token 与 Shiro 提供会话管理，[原生 JWT 示例](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md)演示 Bearer 验签与订单授权。
本维护线已移除 Spring Security 适配器。许可证校验改用 ddd4j-quarkus-extension-license，Java 包名和配置保持兼容。
