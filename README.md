<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus"><img src="docs/assets/branding/ddd4j-quarkus-logo-v1.png" width="104" alt="DDD4J Quarkus"></a>
</p>

<h1 align="center">DDD4J Quarkus</h1>

<p align="center">
  <strong>在 Quarkus 云原生应用中使用 DDD4J 的仓储、命令总线和领域事件</strong>
</p>

<p align="center">
  <a href="pom.xml"><img src="https://img.shields.io/badge/Java-17-ED8B00" alt="Java 17"></a>
  <a href="ddd4j-quarkus-dependencies/pom.xml"><img src="https://img.shields.io/badge/Quarkus-3.40.2.1-4695EB" alt="Quarkus 3.40.2.1"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml?query=branch%3Afeature%2F3.3.x"><img src="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml/badge.svg?branch=feature%2F3.3.x" alt="CI · feature/3.3.x"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/blob/master/LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-2563EB" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <a href="README.en.md">English</a> ·
  <a href="#quickstart">快速开始</a> ·
  <a href="#integration">接入项目</a> ·
  <a href="#samples">订单示例</a> ·
  <a href="#architecture">架构</a> ·
  <a href="#configuration">配置</a> ·
  <a href="#modules">模块</a> ·
  <a href="#versions">版本</a> ·
  <a href="#docs">文档</a> ·
  <a href="#contributing">贡献</a>
</p>

**DDD4J Quarkus** 将 [DDD4J](https://github.com/ddd-4-java/ddd4j) 的领域模型接入 Quarkus。以订单为例，聚合决定订单能否支付或取消，应用服务通过仓储读写订单。分层示例用 CDI 注入内存仓储，让你可以直接测试订单规则。

<p align="center">
  <img src="assets/ddd4j-quarkus-layers.zh-CN.svg" width="100%" alt="Quarkus 云原生应用定义用例和事务边界，DDD4J Quarkus 通过 CDI 装配适配器，DDD4J 提供聚合根、仓储接口、命令与领域事件。">
</p>

**当前分支** · `feature/3.3.x` · Quarkus 3.40.2.1 · JDK 17 / 21 · DDD4J 2.0.x · [其他版本](#versions)

已有 Quarkus 应用可以直接[添加依赖](#integration)。想了解谁可以支付和发货，请看[订单示例](#samples)。

<a id="quickstart"></a>

## 快速开始 · 在 Quarkus 中处理一笔订单

使用 [JWT 示例](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) 启动真实的 Quarkus HTTP 服务。买家创建并支付订单，发货员完成发货。示例使用临时密钥和内存订单，无需外部数据库或独立身份服务。

### 1. 构建示例

准备 JDK 17、Git、Bash、curl 7.71+ 和 Python 3。仓库自带 Maven 3.9.16。请使用 JDK 17 编译公开的上游快照。本项目同时在 JDK 17 和 21 上验证，详见[版本选择](#versions)。

```bash
git clone --branch feature/3.3.x https://github.com/ddd-4-java/ddd4j-quarkus.git
cd ddd4j-quarkus
```

在仓库根目录选择一种构建方式。首次体验可以直接使用公开源码。

<details>
<summary>从 GitHub 和 Maven Central 构建，无需私有仓库账号</summary>

[构建脚本](scripts/install-public-snapshots.sh) 从固定提交构建 Easy4J 和 DDD4J，安装到临时 Maven 仓库，再由 Wrapper 构建并测试示例。[公开仓库配置](.github/maven/public-settings.xml) 仅在子 Shell 中生效。

```bash
(
  set -e
  unset MAVEN_SETTINGS_XML
  export RUNNER_TEMP="$(mktemp -d)"
  export DDD4J_QUARKUS_CI_REPO="$RUNNER_TEMP/m2"
  export MAVEN_ARGS="--settings=$PWD/.github/maven/public-settings.xml"
  bash scripts/install-public-snapshots.sh
  ./mvnw -B -ntp -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    -Dmaven.settings="$PWD/.github/maven/public-settings.xml" \
    -pl :ddd4j-quarkus-sample-jwt -am clean verify -DskipTests=false
)
```

</details>

<details>
<summary>使用已配置的 DDD4J 快照仓库</summary>

```bash
./mvnw -B -ntp -pl :ddd4j-quarkus-sample-jwt -am clean verify -DskipTests=false
```

</details>

### 2. 运行 JWT 订单示例

在仓库根目录运行打包验证脚本。它会生成一次性口令，先后启动轻量认证和完整交易两个进程，在随机端口发起请求，验证后关闭服务。

```bash
python3 -B scripts/verify-jwt-runner.py
```

两种模式分别输出以下结果。

```text
JWT packaged runner passed, trade = False
JWT packaged runner passed, trade = True
```

### 3. 验证访问权限

[验证脚本](scripts/verify-jwt-runner.py) 检查匿名请求返回 `401`、其他买家支付返回 `403`、跨租户支付返回 `404`。买家支付得到 `PAID`，发货员发货得到 `SHIPPED`。

需要手工调用时，按 [JWT 运行指南](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) 设置临时口令并启动 `quarkus-run.jar`。设置 `DEMO_TRADE=false` 可仅运行身份认证。请勿在日志中输出口令和令牌。

<a id="integration"></a>

## 接入已有 Quarkus 应用

保留项目原有的父 POM 和 Quarkus 平台 BOM。在 `pom.xml` 中导入 [DDD4J Quarkus BOM](ddd4j-quarkus-bom/pom.xml)，再按需选择模块。下面以 DDD 和 Panache 为例。

当前分支使用 `3.3.x.20260630-SNAPSHOT`。请确认应用的 Maven 仓库能解析该快照。快速开始中的 `verify` 只构建和验证示例及其依赖，不会把本仓库的模块安装到本地 Maven 仓库。

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>io.ddd4j.quarkus</groupId>
      <artifactId>ddd4j-quarkus-bom</artifactId>
      <version>3.3.x.20260630-SNAPSHOT</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <dependency>
    <groupId>io.ddd4j.quarkus</groupId>
    <artifactId>ddd4j-quarkus-ddd</artifactId>
  </dependency>
  <dependency>
    <groupId>io.ddd4j.quarkus</groupId>
    <artifactId>ddd4j-quarkus-data-panache</artifactId>
  </dependency>
</dependencies>
```

`ddd4j-quarkus-ddd` 提供 DDD、CQRS 和事件存储集成。使用其他持久化方案时可以省略 `ddd4j-quarkus-data-panache`。要查看本分支如何接入原生 JWT，请参考 [JWT 示例的 POM](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/pom.xml)。

<details>
<summary>新项目也可以继承 DDD4J Quarkus 父 POM</summary>

[ddd4j-quarkus-parent](ddd4j-quarkus-parent/pom.xml) 统一管理两个 BOM 和构建插件。继承后，应用只需声明所用模块的依赖。

```xml
<parent>
  <groupId>io.ddd4j.quarkus</groupId>
  <artifactId>ddd4j-quarkus-parent</artifactId>
  <version>3.3.x.20260630-SNAPSHOT</version>
  <relativePath/>
</parent>
```

</details>

<a id="samples"></a>

## 订单示例 · 角色、订单归属与租户隔离

买家创建了一笔订单。同一租户下的另一位买家能替他付款吗？如果其他租户知道订单 ID，又能看到什么？[验证脚本](scripts/verify-jwt-runner.py)在[快速开始](#quickstart)中用四个账户验证这些边界。

| 操作 | 预期结果 |
| --- | --- |
| 未登录时请求 `GET /me` | HTTP 401 |
| 同一租户的另一位买家为该订单付款 | HTTP 403 |
| 另一租户的用户为该订单付款 | HTTP 404，不暴露订单是否存在 |
| 买家尝试发货 | HTTP 403 |
| 订单所有者付款，发货员发货 | 订单状态依次变为 `PAID` 和 `SHIPPED` |
| 注销后使用原令牌请求 `GET /me` | HTTP 401 |

### 选择示例应用

[示例工程](ddd4j-quarkus-samples/README.md) 包含 14 个模块。JWT 和会话示例提供运行包，分层订单和消息示例可通过测试进入。

| 主题 | 模块 | 建议尝试 |
| --- | --- | --- |
| 认证与交易 | [jwt](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) | 独立运行，验证身份、撤销、角色与租户隔离 |
| 会话认证 | [auth-satoken](ddd4j-quarkus-samples/ddd4j-quarkus-sample-auth-satoken) · [auth-shiro](ddd4j-quarkus-samples/ddd4j-quarkus-sample-auth-shiro) | 比较 satoken 请求头与 Shiro 的 X-Session-Id，注销后再次请求 |
| 分层订单 | [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | 通过[分层集成测试](#architecture)跟踪下单、支付和发货 |
| 订单消息 | [mq-disruptor](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-disruptor/README.md) · [mq-kafka](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-kafka/README.md) · [mq-rabbitmq](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-rabbitmq/README.md) | 比较进程内事件与真实 Broker 投递 |
| 领域与用例 | [domain](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain) · [app](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app) · [client](ddd4j-quarkus-samples/ddd4j-quarkus-sample-client) | 订单聚合、应用服务及命令和返回值 |
| 适配与契约 | [adapter](ddd4j-quarkus-samples/ddd4j-quarkus-sample-adapter) · [infrastructure](ddd4j-quarkus-samples/ddd4j-quarkus-sample-infrastructure) · [common](ddd4j-quarkus-samples/ddd4j-quarkus-sample-common) · [api](ddd4j-quarkus-samples/ddd4j-quarkus-sample-api) | HTTP 资源、仓储实现和共享协议 |

Sa-Token 和 Shiro 示例用演示用户标识创建会话。接入实际系统时，先校验账号凭据，再从业务权限数据源加载角色与权限。

<a id="architecture"></a>

## Quarkus 如何装配订单仓储

分层订单示例和 JWT 应用分别运行。[LayeredOrderApplicationTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java) 通过 `@QuarkusTest` 启动 [OrderResource](ddd4j-quarkus-samples/ddd4j-quarkus-sample-adapter/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java)，向 `POST /api/orders/{id}/pay` 发送请求。[OrderApplicationService](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) 加载订单、调用聚合，再保存结果并返回 DTO。

```java
public OrderDTO payOrder(Long orderId) {
    Order order = findRequired(orderId);
    order.pay();
    return orderMapper.toDTO(orderRepository.save(order));
}
```

[Order.pay()](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) 只允许新建订单支付。状态检查通过后，聚合修改自身状态并登记领域事件。

```java
public void pay() {
    assertStatus(OrderStatus.CREATED, "only created order can be paid");
    this.status = OrderStatus.PAID;
    registerEvent(new OrderPaidEvent(id, orderNo));
}
```

应用服务只依赖 [OrderRepository](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) 接口。[LayeredSampleConfig](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) 用 CDI 生产者方法为分层测试提供内存仓储。可以对照基础设施模块中的 [OrderRepositoryImpl](ddd4j-quarkus-samples/ddd4j-quarkus-sample-infrastructure/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) 阅读持久化逻辑。

```java
@Produces
@Singleton
public OrderRepository orderRepository() {
    return new InMemoryOrderRepository();
}
```

已配置快照仓库时，可从根目录运行以下命令。使用公开源码时，将快速开始构建命令中的 `:ddd4j-quarkus-sample-jwt` 换成 `:ddd4j-quarkus-sample-layered`。测试会依次验证 `CREATED`、`PAID` 和 `SHIPPED`。

```bash
./mvnw -B -ntp -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
```

<a id="configuration"></a>

## 应用配置

在 `src/main/resources/application.properties` 中配置已引入的模块。例如，下面的应用监听 8081 端口，并为 `ddd4j-quarkus-cache` 选择本地缓存。

```properties
quarkus.http.port=8081
ddd4j.cache.default-type=CAFFEINE
```

- **缓存** · [缓存配置](ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheConfig.java) 默认使用 `CAFFEINE`，也支持 `GUAVA` 和 `HUTOOL`。[构建步骤](ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheBuildItemProducer.java) 会校验类型，修改后需要重新构建。
- **原生 JWT** · [默认验证器](ddd4j-quarkus-auth/ddd4j-quarkus-auth-jwt/src/main/java/io/ddd4j/quarkus/auth/jwt/Ddd4jJwtQuarkusConfig.java) 读取 `ddd4j.jwt.public-key`（Base64 编码的 X.509 RSA 公钥）、`ddd4j.jwt.issuer` 和 `ddd4j.jwt.audience`。需要令牌撤销时，提供自己的 `JwtVerifier`。示例的 [DemoTokens](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/src/main/java/io/ddd4j/quarkus/sample/jwt/DemoTokens.java) 将撤销记录保存在进程内。

<a id="modules"></a>

## Maven 模块

[DDD4J](https://github.com/ddd-4-java/ddd4j) 的 `io.ddd4j:ddd4j-runtime-quarkus` 提供 CDI、CQRS 和事件存储的通用运行时绑定。本仓提供 Quarkus 集成模块与示例。使用 Spring Boot 的项目可参考 [DDD4J Boot](https://github.com/ddd-4-java/ddd4j-boot)。

| 模块 | 用途 |
| --- | --- |
| [dependencies](ddd4j-quarkus-dependencies) · [bom](ddd4j-quarkus-bom) · [parent](ddd4j-quarkus-parent) | 管理平台依赖、业务项目可导入的模块版本和构建插件 |
| [ddd](ddd4j-quarkus-ddd) · [web](ddd4j-quarkus-web) | 接入 DDD、CQRS、事件存储与 Web 健康检查 |
| [data](ddd4j-quarkus-data) · [cache](ddd4j-quarkus-cache) | JPA、Panache、事件存储、数据权限、加密、审计与缓存配置 |
| [auth](ddd4j-quarkus-auth) | 每个应用只接入一种身份认证方案，可选 Sa-Token、Shiro 或原生 JWT |
| [mq](ddd4j-quarkus-mq) | 消息核心、Broker 适配器和集成测试设施 |
| [extensions](ddd4j-quarkus-extensions) | 参数校验、Jackson、Excel、许可证、Testcontainers 等扩展 |

[RocketMQ 模块](ddd4j-quarkus-mq/ddd4j-quarkus-mq-rocketmq) 已包含隔离日志实现。测试中，[Testcontainers 扩展](ddd4j-quarkus-extensions/ddd4j-quarkus-extension-testcontainers) 以 `test` 范围提供 Docker Java 与 HttpClient 5 的兼容支持，[MQ 测试模块](ddd4j-quarkus-mq/ddd4j-quarkus-mq-testcontainers) 负责 Broker 容器生命周期。

<a id="versions"></a>

## 版本兼容矩阵

| 维护分支 | JDK | Maven Wrapper | Quarkus | DDD4J |
| --- | --- | --- | --- | --- |
| [feature/4.0.x](https://github.com/ddd-4-java/ddd4j-quarkus/tree/feature/4.0.x) | 21 | `./mvnw-quarkus` · 4.0.0-rc-6 | 3.40.2.1 | 3.0.x |
| [feature/3.3.x](https://github.com/ddd-4-java/ddd4j-quarkus/tree/feature/3.3.x) | 17 / 21 | `./mvnw` · 3.9.16 | 3.40.2.1 | 2.0.x |

两个分支都使用 Quarkus 3。分支号对应 DDD4J Quarkus 的版本。当前分支的快照版本见 [BOM](ddd4j-quarkus-bom/pom.xml)。

<a id="docs"></a>

## 文档与社区

- **从示例开始** · [示例索引](ddd4j-quarkus-samples/README.md) · [鉴权迁移](docs/MIGRATION-auth-security-to-satoken.md)
- **构建与维护** · [依赖维护](docs/weekly-dependencies.md) · [安全检查](docs/superpowers/specs/2026-12-17-security-gate.md)

<a id="contributing"></a>

### 参与贡献

欢迎通过 [Issues](https://github.com/ddd-4-java/ddd4j-quarkus/issues) 提交可复现的问题或讨论设计。提交 Pull Request 前，请阅读[贡献指南](CONTRIBUTING.md)，为改动补充测试，并注明使用的分支、JDK 和复现命令。

<a id="33x-消息往返与零跳过验收"></a>

<details>
<summary>从空 Maven 仓库执行完整验证</summary>

以下命令适用于已配置快照仓库的环境。请先启动 Docker。公开 PR 通过[上游源码构建脚本](scripts/install-public-snapshots.sh)准备快照依赖。

```bash
export DDD4J_QUARKUS_CI_REPO="$(mktemp -d)"
./mvnw -B -U -f .github/maven/ddd4j-remote-consumer/pom.xml \
  -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
  -Dmaven.resolver.transport=wagon dependency:go-offline
python3 -B ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py
./mvnw -B -U -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" clean verify -DskipTests=false
python3 -B scripts/verify-test-reports.py --reject-skipped \
  --require-test io.ddd4j.quarkus.mq.mqttmica.MicaMqttQuarkusIntegrationTest#shouldPublishAndConsumeOrderCreatedEventEndToEnd \
  --require-test io.ddd4j.quarkus.mq.mqttmica.MicaMqttContainerClientIntegrationTest#shouldPublishAndConsumeEventThroughRealMicaMqttContainer \
  --require-test io.ddd4j.quarkus.mq.ons.OnsQuarkusIntegrationTest#shouldPublishAndConsumeOrderCreatedEventEndToEnd .
```

完整构建要求测试零跳过。[CI](.github/workflows/ci.yml) 在 JDK 17 和 21 上执行验证。Mica MQTT 通过 Mosquitto 验证两种装配方式。ONS 使用真实 SDK、本地 TLS/gRPC 端点和容器内的 RocketMQ 验证订单投递与消费确认。托管服务的账号和权限仍需在目标环境验证。

**构建说明**

- `feature/3.3.x` 使用 JDK 17、Maven 3.9.16 和 POM 模型 `4.0.0`。请在仓库根目录运行 `./mvnw`。
- [Maven 配置流程](.github/actions/configure-maven/action.yml) 将公开 PR 与受保护构建分开。前者从固定提交构建依赖，后者使用 `MAVEN_SETTINGS_XML` 中的只读凭据下载已发布快照。请勿将凭据写入仓库、Issue 或构建日志。
- 使用[日志检查脚本](scripts/verify-quarkus-log.py)检查 Quarkus 配置告警。

历史记录见 [P5-A](docs/CAPABILITY-ALIGNMENT.md) 与 [P5-B0](docs/P5-B0-LOCAL-VERIFICATION.md)。

</details>

### 许可证

DDD4J Quarkus 使用 [Apache License 2.0](https://github.com/ddd-4-java/ddd4j-quarkus/blob/master/LICENSE)。
