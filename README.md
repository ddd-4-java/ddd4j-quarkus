<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus"><img src="docs/assets/branding/ddd4j-quarkus-logo-v1.png" width="112" alt="Ddd4j Quarkus"></a>
</p>

<h1 align="center">Ddd4j Quarkus</h1>

<p align="center">
  <strong>面向 Quarkus 的领域驱动设计（DDD）与 CQRS 开发框架</strong>
</p>

<p align="center">
  <a href="pom.xml"><img src="https://img.shields.io/badge/Java-21-ED8B00" alt="Java 21"></a>
  <a href="ddd4j-quarkus-dependencies/pom.xml"><img src="https://img.shields.io/badge/Quarkus-3.40.2.1-4695EB" alt="Quarkus 3.40.2.1"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml?query=branch%3Amaster"><img src="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml/badge.svg?branch=master" alt="CI · master"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-2563EB" alt="Apache License 2.0"></a>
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
POST /api/orders/{id}/pay
  └─ Quarkus REST → Application service → Order.pay()
                                         ├─ CREATED → PAID → HTTP 200
                                         └─ PAID / SHIPPED → HTTP 409
```

- **第一次接触 DDD** → [运行分层订单](#quickstart)，了解业务规则如何决定 HTTP 响应。
- **正在开发交易系统** → [跟踪商品交易](ddd4j-quarkus-samples/TRADE.md)，从成交价快照、重复支付一路读到事务回滚和 Outbox。
- **已有 Quarkus 项目** → [导入 BOM](#integration)，选择需要的数据、鉴权和消息模块。

<a id="quickstart"></a>

## 快速开始

用 [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) 创建一笔订单，支付、发货，再尝试取消。默认使用内存仓储，无需单独启动数据库或消息服务。

### 1. 获取源码

准备 JDK 21、Git、Bash、curl 7.71+ 和 Python 3。仓库自带 Maven Wrapper。默认分支 `master` 跟随 `feature/4.0.x`，使用 JDK 17 请看[版本选择](#versions)。

```bash
git clone --branch master https://github.com/ddd-4-java/ddd4j-quarkus.git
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
  ./mvnw-quarkus -B -ntp -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    -Dmaven.settings="$PWD/.github/maven/public-settings.xml" \
    -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
)
```

<details>
<summary>已配置 Ddd4j 快照仓库？使用这条命令即可</summary>

```bash
./mvnw-quarkus -B -ntp -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
```

</details>

### 3. 启动应用

从仓库根目录启动应用。运行时请保留完整的 `quarkus-app` 目录。

```bash
java -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

在另一个终端执行以下请求。先从响应中取出订单 ID，后续操作都使用这笔订单。

```bash
base=http://127.0.0.1:8080
curl -fsS "$base/hello"
id=$(curl -fsS -H 'Content-Type: application/json' \
  -d '{"orderNo":"Q-1001","buyerId":"buyer-1","buyerName":"Ada"}' \
  "$base/api/orders" | python3 -c 'import json, sys; print(json.load(sys.stdin)["data"]["id"])')

curl -fsS "$base/api/orders/$id"
curl -fsS -X POST "$base/api/orders/$id/pay"
curl -fsS -X POST "$base/api/orders/$id/ship"
curl -fsS "$base/api/orders/$id"
curl -i -sS -X POST "$base/api/orders/$id/cancel"
```

观察响应里的 `data.status`，它会从 `CREATED` 变为 `PAID`，再变为 `SHIPPED`。最后一次请求应返回 **HTTP 409 Conflict**，消息为 `shipped order cannot be cancelled`。这就是订单聚合对已发货订单的保护。

<details>
<summary>换用 Panache 和 H2，重放同一组请求</summary>

按 `Ctrl+C` 停止应用，再用同一个运行包启动 H2 模式。

```bash
java -Dquarkus.profile=panache -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

[配置文件](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/resources/application.properties) 会启用 Hibernate ORM 和内存 H2。两种模式都会在进程退出后清空数据。同一次 H2 运行中重复下单请更换 `orderNo`。

</details>

<a id="architecture"></a>

## 项目架构

以 `POST /api/orders/{id}/pay` 为例。HTTP 资源接收订单 ID，应用服务通过仓储加载订单，由聚合判断能否支付。切换仓储时，这条规则保持不变。

```mermaid
flowchart LR
    HTTP["OrderResource"] --> App["OrderApplicationService"]
    App -->|pay| Order["Order"]
    Order -->|register| Event["OrderPaidEvent"]
    App -->|find / save| Port["OrderRepository"]
    Port -.-> Memory["InMemoryOrderRepository"]
    Port -.-> DB["Panache + H2"]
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
| [OrderResource](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) → [OrderApplicationService](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) | 请求如何进入 `payOrder`，以及保存后的聚合如何转换为 DTO |
| [OrderRepository](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) → [LayeredSampleConfig](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) | CDI 如何为同一个仓储接口选择内存实现或数据库实现 |
| [OrderRepositoryImpl](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) → [LayeredOrderApplicationTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java) | 检查 Panache 持久化逻辑，跟随测试重放订单生命周期 |

**事件何时发出？** Panache 仓储在事务提交后发布进程内事件。进程在提交和发布之间退出时，回调可能丢失。需要持久化待投递事件时，请看[交易示例中的 Outbox](ddd4j-quarkus-samples/TRADE.md)。

<a id="samples"></a>

## 示例应用

[示例工程](ddd4j-quarkus-samples/README.md) 包含 13 个独立应用和 13 个共享模块。分层订单适合阅读聚合与仓储，商品交易适合比较不同技术选型下的同一套业务流程。

| 想了解什么 | 可运行应用 | 默认端口 | 建议尝试 |
| --- | --- | --- | --- |
| 分层架构 | [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | 8080 | 切换内存仓储与 Panache/H2 |
| 商品交易 | [panache](ddd4j-quarkus-samples/ddd4j-quarkus-sample-panache) | 8091 | 修改商品价格后查询已下单的成交价 |
| CQRS | [cqrs](ddd4j-quarkus-samples/ddd4j-quarkus-sample-cqrs) | 8092 | 发出命令，比较执行投影前后的读模型 |
| 会话鉴权 | [satoken](ddd4j-quarkus-samples/ddd4j-quarkus-sample-satoken) · [shiro](ddd4j-quarkus-samples/ddd4j-quarkus-sample-shiro) | 8093 / 8094 | 用不同角色下单和发货，再注销并重试 |
| 原生 JWT | [jwt](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) | 8080 | 验证 Bearer 签名、角色权限与令牌撤销 |
| MySQL 同步访问 | [jpa](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jpa) · [mybatis](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mybatis) · [mybatisplus](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mybatisplus) | 8095 / 8096 / 8097 | 对照实体锁、XML 映射和 MyBatis-Plus 拦截器 |
| MySQL 响应式访问 | [r2dbc](ddd4j-quarkus-samples/ddd4j-quarkus-sample-r2dbc) | 8098 | 跟踪连接、订阅取消和事务回滚 |
| 订单消息 | [mq-disruptor](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-disruptor) · [mq-kafka](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-kafka) · [mq-rabbitmq](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-rabbitmq) | 各 8080 | 比较进程内事件与通过 Broker 投递的消息 |

- [交易 HTTP 手册](ddd4j-quarkus-samples/TRADE.md) 给出请求顺序和预期结果。[MySQL 指南](ddd4j-quarkus-samples/STORES.md) 提供一同启动示例库和应用的脚本。
- Sa-Token 和 Shiro 默认运行完整交易，使用 [`-Pauth-lite`](ddd4j-quarkus-samples/README.md#认证应用的两种构建方式) 构建轻量认证包。JWT 在启动时设置 `DEMO_TRADE=false` 即可切换。
- [订单与消息指南](ddd4j-quarkus-samples/ORDERS.md) 包含临时 Kafka 和 RabbitMQ 的启动方法。多个应用共用 8080 时，可用 `QUARKUS_HTTP_PORT` 指定不同端口。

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

已有 Quarkus 项目可以保留自己的父 POM 和 Quarkus 平台 BOM。以下片段适用于能解析 `4.0.x.20260630-SNAPSHOT` 的 Maven 仓库。把条目合并到现有 `pom.xml` 的对应节点中。快速开始使用的是临时仓库，单独的业务项目需要能解析这些构件。

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>io.ddd4j.quarkus</groupId>
      <artifactId>ddd4j-quarkus-bom</artifactId>
      <version>4.0.x.20260630-SNAPSHOT</version>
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
  <version>4.0.x.20260630-SNAPSHOT</version>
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

[示例索引](ddd4j-quarkus-samples/README.md) · [鉴权迁移](docs/MIGRATION-auth-security-to-satoken.md) · [Maven 4 与 Quarkus](docs/MAVEN4-QUARKUS-SETTINGS-WORKAROUND.md) · [依赖维护](docs/DEPENDENCY-MAINTENANCE.md) · [安全检查](docs/superpowers/specs/2026-12-17-security-gate.md)

[Security gate](.github/workflows/security.yml) 由 `master` 定时或手动调度两条维护线，逐条核对提交、扫描结果与报告摘要。

<a id="contributing"></a>
<a id="p5-a-发布依赖与本地构建"></a>

## 参与贡献

欢迎通过 [Issues](https://github.com/ddd-4-java/ddd4j-quarkus/issues) 提交可复现的问题或讨论设计。提交 Pull Request 前，请阅读[贡献指南](CONTRIBUTING.md)，为改动补充测试，并注明使用的分支、JDK 和复现命令。

<details>
<summary>从空 Maven 仓库执行完整验证</summary>

请先启动 Docker。`master` 和公开 PR 通过[上游源码构建脚本](scripts/install-public-snapshots.sh)准备快照依赖。

```bash
(
  set -e
  unset MAVEN_SETTINGS_XML
  export RUNNER_TEMP="$(mktemp -d)"
  export DDD4J_QUARKUS_CI_REPO="$RUNNER_TEMP/m2"
  export MAVEN_ARGS="--settings=$PWD/.github/maven/public-settings.xml"
  bash scripts/install-public-snapshots.sh
  ./mvnw-quarkus -B -U -f .github/maven/ddd4j-remote-consumer/pom.xml \
    -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    -Dmaven.resolver.transport=wagon dependency:go-offline
  python3 -B ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py
  ./mvnw-quarkus -B -U -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" -Dmaven.settings="$PWD/.github/maven/public-settings.xml" clean verify -DskipTests=false
  python3 -B scripts/verify-test-reports.py --reject-skipped .
)
```

BOM 校验分别检查 Quarkus 3 的默认版本和项目实际使用的 Connector/J 26.10.0。完整构建要求测试零跳过。[CI 工作流](.github/workflows/ci.yml) 还会检查构建日志、轻量认证包和各个消息适配器。ONS 测试使用本地 gRPC 端点和容器中的 RocketMQ，托管服务的凭据和权限需在目标环境验证。

**构建说明**

- `feature/4.0.x` 使用 Maven 模型 `4.1.0`。Quarkus 测试启动时的工作区读取器仍需 `<modules>`，遇到 `Unrecognised tag: subprojects` 时请检查聚合 POM，并使用 `./mvnw-quarkus`。
- [Maven 配置流程](.github/actions/configure-maven/action.yml) 在默认分支和公开 PR 上从固定提交构建依赖。两条受保护的维护线使用 `MAVEN_SETTINGS_XML` 中的只读凭据下载已发布快照。请勿将凭据写入仓库、Issue 或构建日志。
- [日志检查](scripts/verify-quarkus-log.py) 检测 JaCoCo 插桩失败和 macOS 上的 Netty DNS 回退。R2DBC 示例为 Intel 与 Apple Silicon 提供原生解析器。

历史记录见 [P5-A](docs/superpowers/specs/2026-09-08-quarkus-production-extension-convergence-design.md#9-p5-a-本地完成证据2026-09-09) 与 [P5-B0](docs/P5-B0-LOCAL-VERIFICATION.md)。

</details>

## 许可证

Ddd4j Quarkus 使用 [Apache License 2.0](LICENSE)。
