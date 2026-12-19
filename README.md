<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus"><img src="docs/assets/branding/ddd4j-quarkus-logo-v1.png" width="112" alt="Ddd4j Quarkus"></a>
</p>

<h1 align="center">Ddd4j Quarkus</h1>

<p align="center">
  <strong>面向 Quarkus 的领域驱动设计（DDD）与 CQRS 开发框架</strong>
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
  <a href="#architecture">项目架构</a> ·
  <a href="#samples">示例应用</a> ·
  <a href="#integration">接入项目</a> ·
  <a href="#configuration">配置</a> ·
  <a href="#modules">模块</a> ·
  <a href="#docs">文档</a> ·
  <a href="#contributing">参与贡献</a>
</p>

**Ddd4j Quarkus** 把 [Ddd4j](https://github.com/ddd-4-java/ddd4j) 的聚合、仓储、命令与事件接入 Quarkus。你可以用 Java 编写业务规则，用 CDI 装配应用服务和仓储，再按需要引入 Panache、读写分离或消息中间件。

```text
POST /orders/{id}/pay
  └─ Quarkus REST → JWT → OrderResource
                          ├─ Buyer            → PAID → HTTP 200
                          ├─ Another buyer   → HTTP 403
                          └─ Another tenant  → HTTP 404
```

- **接入身份认证** → [运行 JWT 订单示例](#quickstart)，验证买家、发货员和不同租户的访问边界。
- **第一次接触 DDD** → [阅读分层订单](#architecture)，沿支付请求找到应用服务、聚合与仓储。
- **已有 Quarkus 项目** → [导入 BOM](#integration)，选择需要的数据、鉴权和消息模块。

<a id="quickstart"></a>

## 快速开始

使用 [JWT 示例](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) 启动真实的 Quarkus HTTP 服务。买家创建并支付订单，发货员完成发货。示例使用临时密钥和内存订单，无需外部数据库或独立身份服务。

### 1. 获取源码

准备 JDK 17、Git、Bash、curl 7.71+ 和 Python 3。仓库自带 Maven 3.9.16。请使用 JDK 17 编译公开的上游快照。本项目同时在 JDK 17 和 21 上验证，详见[版本选择](#versions)。

```bash
git clone --branch feature/3.3.x https://github.com/ddd-4-java/ddd4j-quarkus.git
cd ddd4j-quarkus
```

### 2. 构建示例

**无需私有仓库账号。** 下面的命令从 GitHub 获取固定版本的 Easy4J 与 Ddd4j，在临时 Maven 仓库中构建快照依赖，再编译并测试示例。Maven 和 Quarkus 测试都使用[公开仓库配置](.github/maven/public-settings.xml)，只需访问 GitHub 和 Maven Central。括号内的设置只在本次构建中生效。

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

<details>
<summary>已配置 Ddd4j 快照仓库？使用这条命令即可</summary>

```bash
./mvnw -B -ntp -pl :ddd4j-quarkus-sample-jwt -am clean verify -DskipTests=false
```

</details>

### 3. 启动应用

在仓库根目录运行打包验证脚本。它会生成一次性口令，先后启动轻量认证和完整交易两个进程，在随机端口发起请求，验证后关闭服务。

```bash
python3 -B scripts/verify-jwt-runner.py
```

两种模式分别输出以下结果。

```text
JWT packaged runner passed, trade = False
JWT packaged runner passed, trade = True
```

[验证脚本](scripts/verify-jwt-runner.py) 检查匿名请求返回 `401`、其他买家支付返回 `403`、跨租户支付返回 `404`。买家支付得到 `PAID`，发货员发货得到 `SHIPPED`。

需要手工调用时，按 [JWT 运行指南](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) 设置临时口令并启动 `quarkus-run.jar`。设置 `DEMO_TRADE=false` 可仅运行身份认证。请勿在日志中输出口令和令牌。

<a id="architecture"></a>

## 项目架构

分层订单示例独立于上面的 JWT 应用。它通过 `@QuarkusTest` 启动 HTTP 资源，向 `POST /api/orders/{id}/pay` 发送请求。应用服务通过仓储加载订单，聚合决定是否允许支付。

```mermaid
flowchart LR
    HTTP["OrderResource"] --> App["OrderApplicationService"]
    App -->|pay| Order["Order"]
    Order -->|register| Event["OrderPaidEvent"]
    App -->|find / save| Port["OrderRepository"]
    Port -.-> Memory["InMemoryOrderRepository"]
```

[Order.pay()](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) 只允许新建订单支付。状态检查通过后，聚合修改自身状态并登记领域事件。

```java
public void pay() {
    assertStatus(OrderStatus.CREATED, "only created order can be paid");
    this.status = OrderStatus.PAID;
    registerEvent(new OrderPaidEvent(id, orderNo));
}
```

| 从哪里读起 | 关注什么 |
| --- | --- |
| [OrderResource](ddd4j-quarkus-samples/ddd4j-quarkus-sample-adapter/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) → [OrderApplicationService](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) | 请求如何进入 `payOrder`，以及保存后的聚合如何转换为 DTO |
| [OrderRepository](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) → [LayeredSampleConfig](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) | CDI 如何将内存仓储注入应用服务 |
| [OrderRepositoryImpl](ddd4j-quarkus-samples/ddd4j-quarkus-sample-infrastructure/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) → [LayeredOrderApplicationTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java) | 对照基础设施仓储和分层测试中使用的内存实现 |

已配置快照仓库时，可从根目录运行以下命令。使用公开源码时，将快速开始构建命令中的 `:ddd4j-quarkus-sample-jwt` 换成 `:ddd4j-quarkus-sample-layered`。测试会依次验证 `CREATED`、`PAID` 和 `SHIPPED`。

```bash
./mvnw -B -ntp -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
```

<a id="samples"></a>

## 示例应用

[示例工程](ddd4j-quarkus-samples/README.md) 包含 14 个模块。JWT 和会话示例提供运行包，分层订单和消息示例可通过测试进入。

| 主题 | 模块 | 建议尝试 |
| --- | --- | --- |
| 认证与交易 | [jwt](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) | 独立运行，验证身份、撤销、角色与租户隔离 |
| 会话认证 | [auth-satoken](ddd4j-quarkus-samples/ddd4j-quarkus-sample-auth-satoken) · [auth-shiro](ddd4j-quarkus-samples/ddd4j-quarkus-sample-auth-shiro) | 比较 satoken 请求头与 Shiro 的 X-Session-Id，注销后再次请求 |
| 分层订单 | [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | 通过 Quarkus 集成测试跟踪下单、支付和发货 |
| 订单消息 | [mq-disruptor](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-disruptor/README.md) · [mq-kafka](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-kafka/README.md) · [mq-rabbitmq](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-rabbitmq/README.md) | 比较进程内事件与真实 Broker 投递 |
| 领域与用例 | [domain](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain) · [app](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app) · [client](ddd4j-quarkus-samples/ddd4j-quarkus-sample-client) | 订单聚合、应用服务及命令和返回值 |
| 适配与契约 | [adapter](ddd4j-quarkus-samples/ddd4j-quarkus-sample-adapter) · [infrastructure](ddd4j-quarkus-samples/ddd4j-quarkus-sample-infrastructure) · [common](ddd4j-quarkus-samples/ddd4j-quarkus-sample-common) · [api](ddd4j-quarkus-samples/ddd4j-quarkus-sample-api) | HTTP 资源、仓储实现和共享协议 |

Sa-Token 和 Shiro 示例用演示用户标识创建会话。接入实际系统时，先校验账号凭据，再从业务权限数据源加载角色与权限。

<a id="integration"></a>

## 接入 Quarkus 项目

<a id="versions"></a>

### 版本选择

| 维护分支 | JDK | Maven Wrapper | Quarkus | Ddd4j |
| --- | --- | --- | --- | --- |
| [feature/4.0.x](https://github.com/ddd-4-java/ddd4j-quarkus/tree/feature/4.0.x) | 21 | `./mvnw-quarkus` · 4.0.0-rc-6 | 3.40.2.1 | 3.0.x |
| [feature/3.3.x](https://github.com/ddd-4-java/ddd4j-quarkus/tree/feature/3.3.x) | 17 / 21 | `./mvnw` · 3.9.16 | 3.40.2.1 | 2.0.x |

两个分支都使用 Quarkus 3。分支号对应 Ddd4j Quarkus 的版本。当前分支的快照版本见 [BOM](ddd4j-quarkus-bom/pom.xml)。

### 使用 BOM 管理版本

已有 Quarkus 项目可以保留自己的父 POM 和 Quarkus 平台 BOM。以下片段适用于能解析 `3.3.x.20260630-SNAPSHOT` 的 Maven 仓库。把条目合并到现有 `pom.xml` 的对应节点中。快速开始使用的是临时仓库，单独的业务项目需要能解析这些构件。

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

这里选择了 DDD 与 Panache。使用其他持久化方案时，可移除 `ddd4j-quarkus-data-panache`。新项目也可以继承 [ddd4j-quarkus-parent](ddd4j-quarkus-parent/pom.xml)，复用构建插件配置。

<details>
<summary>使用 Ddd4j Quarkus 父 POM</summary>

```xml
<parent>
  <groupId>io.ddd4j.quarkus</groupId>
  <artifactId>ddd4j-quarkus-parent</artifactId>
  <version>3.3.x.20260630-SNAPSHOT</version>
  <relativePath/>
</parent>
```

</details>

<a id="configuration"></a>

## 配置

按已引入的模块在 `src/main/resources/application.properties` 中配置。下例把应用端口改为 8081，并为 `ddd4j-quarkus-cache` 选择本地缓存实现。

```properties
quarkus.http.port=8081
ddd4j.cache.default-type=CAFFEINE
```

- **缓存** · [缓存配置](ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheConfig.java) 默认使用 `CAFFEINE`，也支持 `GUAVA` 和 `HUTOOL`。[构建步骤](ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheBuildItemProducer.java) 会校验类型，修改后需要重新构建。
- **原生 JWT** · [默认验证器](ddd4j-quarkus-auth/ddd4j-quarkus-auth-jwt/src/main/java/io/ddd4j/quarkus/auth/jwt/Ddd4jJwtQuarkusConfig.java) 读取 `ddd4j.jwt.public-key`（Base64 编码的 X.509 RSA 公钥）、`ddd4j.jwt.issuer` 和 `ddd4j.jwt.audience`。需要令牌撤销时，提供自己的 `JwtVerifier`。示例的 [DemoTokens](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/src/main/java/io/ddd4j/quarkus/sample/jwt/DemoTokens.java) 将撤销记录保存在进程内。

<a id="modules"></a>

## 模块

[Ddd4j](https://github.com/ddd-4-java/ddd4j) 的 `io.ddd4j:ddd4j-runtime-quarkus` 提供 CDI、CQRS 和事件存储的通用运行时绑定。本仓提供 Quarkus 集成模块与示例。使用 Spring Boot 的项目可参考 [Ddd4j Boot](https://github.com/ddd-4-java/ddd4j-boot)。

| 模块 | 用途 |
| --- | --- |
| [dependencies](ddd4j-quarkus-dependencies) · [bom](ddd4j-quarkus-bom) · [parent](ddd4j-quarkus-parent) | 管理平台依赖、业务项目可导入的模块版本和构建插件 |
| [ddd](ddd4j-quarkus-ddd) · [web](ddd4j-quarkus-web) | 接入 DDD、CQRS、事件存储与 Web 健康检查 |
| [data](ddd4j-quarkus-data) · [cache](ddd4j-quarkus-cache) | JPA、Panache、事件存储、数据权限、加密、审计与缓存配置 |
| [auth](ddd4j-quarkus-auth) | 每个应用只接入一种身份认证方案，可选 Sa-Token、Shiro 或原生 JWT |
| [mq](ddd4j-quarkus-mq) | 消息核心、Broker 适配器和集成测试设施 |
| [extensions](ddd4j-quarkus-extensions) | 参数校验、Jackson、Excel、许可证、Testcontainers 等扩展 |

[RocketMQ 模块](ddd4j-quarkus-mq/ddd4j-quarkus-mq-rocketmq) 已包含隔离日志实现。测试中，[Testcontainers 扩展](ddd4j-quarkus-extensions/ddd4j-quarkus-extension-testcontainers) 以 `test` 范围提供 Docker Java 与 HttpClient 5 的兼容支持，[MQ 测试模块](ddd4j-quarkus-mq/ddd4j-quarkus-mq-testcontainers) 负责 Broker 容器生命周期。

<a id="docs"></a>

## 文档

[示例索引](ddd4j-quarkus-samples/README.md) · [鉴权迁移](docs/MIGRATION-auth-security-to-satoken.md) · [依赖维护](docs/weekly-dependencies.md) · [安全检查](docs/superpowers/specs/2026-12-17-security-gate.md)

<a id="contributing"></a>

## 参与贡献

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

## 许可证

Ddd4j Quarkus 使用 [Apache License 2.0](https://github.com/ddd-4-java/ddd4j-quarkus/blob/master/LICENSE)。
