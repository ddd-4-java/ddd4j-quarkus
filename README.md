<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus"><img src="docs/assets/branding/ddd4j-quarkus-logo-v1.png" width="104" alt="DDD4J Quarkus"></a>
</p>

<h1 align="center">DDD4J Quarkus</h1>

<p align="center">
  <strong>在 Quarkus 云原生应用中使用 DDD4J 的仓储、命令总线和领域事件</strong>
</p>

<p align="center">
  <a href="pom.xml"><img src="https://img.shields.io/badge/Java-21-ED8B00" alt="Java 21"></a>
  <a href="ddd4j-quarkus-dependencies/pom.xml"><img src="https://img.shields.io/badge/Quarkus-3.40.2.1-4695EB" alt="Quarkus 3.40.2.1"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml?query=branch%3Amaster"><img src="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml/badge.svg?branch=master" alt="CI · master"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml?query=branch%3Afeature%2F4.0.x"><img src="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml/badge.svg?branch=feature%2F4.0.x" alt="CI · feature/4.0.x"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-2563EB" alt="Apache License 2.0"></a>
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

**DDD4J Quarkus** 将 [DDD4J](https://github.com/ddd-4-java/ddd4j) 的领域模型接入 Quarkus。以订单为例，聚合决定订单能否支付或取消，应用服务通过仓储读写订单。用 CDI 为同一个仓储接口装配内存实现或 Panache 实现，切换存储时就能沿用同一套业务规则。

<p align="center">
  <img src="assets/ddd4j-quarkus-layers.zh-CN.svg" width="100%" alt="Quarkus 云原生应用定义用例和事务边界，DDD4J Quarkus 通过 CDI 装配适配器，DDD4J 提供聚合根、仓储接口、命令与领域事件。">
</p>

**适用分支** · `master` 和 `feature/4.0.x` · Quarkus 3.40.2.1 · JDK 21 · DDD4J 3.0.x · [其他版本](#versions)

已有 Quarkus 应用可以直接[添加依赖](#integration)。想了解支付超时后如何安全重试，请看[商品交易示例](#samples)。

<a id="quickstart"></a>

## 快速开始 · 在 Quarkus 中处理一笔订单

在[分层订单示例](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) 中，已付款的订单可以取消，已发货的订单不能取消。下面用 REST 请求验证这条规则。默认使用内存仓储，运行时无需外部数据库或消息服务。

### 1. 构建示例

准备 JDK 21、Git、Bash、curl 7.71+ 和 Python 3。仓库自带 Maven Wrapper。

```bash
git clone --branch master https://github.com/ddd-4-java/ddd4j-quarkus.git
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
  ./mvnw-quarkus -B -ntp -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    -Dmaven.settings="$PWD/.github/maven/public-settings.xml" \
    -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
)
```

</details>

<details>
<summary>使用已配置的 DDD4J 快照仓库</summary>

```bash
./mvnw-quarkus -B -ntp -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
```

</details>

### 2. 启动应用

从仓库根目录启动应用。运行时请保留完整的 `quarkus-app` 目录。

```bash
java -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

启动后访问 `http://127.0.0.1:8080/hello`。响应中的 `data` 应为 `ddd4j-quarkus`。

### 3. 发货后尝试取消订单

另开一个终端。创建订单后，从响应的 `data.id` 取出订单 ID。

```bash
base=http://127.0.0.1:8080
id=$(curl -fsS -H 'Content-Type: application/json' \
  -d '{"orderNo":"Q-1001","buyerId":"buyer-1","buyerName":"Ada"}' \
  "$base/api/orders" | python3 -c 'import json, sys; print(json.load(sys.stdin)["data"]["id"])')

order="$base/api/orders/$id"
curl -fsS -w '\n' "$order"
curl -fsS -w '\n' -X POST "$order/pay"
curl -fsS -w '\n' -X POST "$order/ship"
curl -sS -w '\nHTTP %{http_code}\n' -X POST "$order/cancel"
curl -fsS -w '\n' "$order"
```

查看每次响应中的 `data.status`。订单创建后为 `CREATED`，支付后变成 `PAID`，发货后变成 `SHIPPED`。取消请求返回 **HTTP 409** 和 `shipped order cannot be cancelled`。最后一次查询仍然是 `SHIPPED`。

把 `orderNo` 改为 `Q-1002`，再运行一次，这次去掉 `/ship` 请求。取消会返回 **HTTP 200**，订单状态变为 `CANCELLED`。两次操作的区别就在 [Order.cancel()](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) 的状态检查。

<details>
<summary>换用 Panache 和 H2，重放同一组请求</summary>

按 `Ctrl+C` 停止应用，再用同一个运行包启动 H2 模式。

```bash
java -Dquarkus.profile=panache -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

[配置文件](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/resources/application.properties) 会启用 Hibernate ORM 和内存 H2。两种模式都会在进程退出后清空数据。同一次 H2 运行中重复下单请更换 `orderNo`。

</details>

<a id="integration"></a>

## 接入已有 Quarkus 应用

保留项目原有的父 POM 和 Quarkus 平台 BOM。在 `pom.xml` 中导入 [DDD4J Quarkus BOM](ddd4j-quarkus-bom/pom.xml)，再按需选择模块。下面以 DDD 和 Panache 为例。

当前分支使用 `4.0.x.20260630-SNAPSHOT`。请确认应用的 Maven 仓库能解析该快照。快速开始中的 `verify` 只构建和验证示例及其依赖，不会把本仓库的模块安装到本地 Maven 仓库。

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

`ddd4j-quarkus-ddd` 提供 DDD、CQRS 和事件存储集成。使用其他持久化方案时可以省略 `ddd4j-quarkus-data-panache`。要运行上面的 REST 应用，请参考 [layered 的 POM](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/pom.xml)，它直接引入 `ddd4j-runtime-quarkus`，并配合 Panache、REST Jackson 和 H2 使用。

<details>
<summary>新项目也可以继承 DDD4J Quarkus 父 POM</summary>

[ddd4j-quarkus-parent](ddd4j-quarkus-parent/pom.xml) 统一管理两个 BOM 和构建插件。继承后，应用只需声明所用模块的依赖。

```xml
<parent>
  <groupId>io.ddd4j.quarkus</groupId>
  <artifactId>ddd4j-quarkus-parent</artifactId>
  <version>4.0.x.20260630-SNAPSHOT</version>
  <relativePath/>
</parent>
```

</details>

<a id="samples"></a>

## 订单示例 · 成交价与支付重试

顾客按每盒 12.50 元的价格订了两盒茶。下单后，商家把单价调到 15 元。这笔订单该收多少钱？如果顾客已付款，收银端却没收到响应，重试时会发生什么？

[启动独立的 Panache 交易应用](ddd4j-quarkus-samples/TRADE.md#构建和启动)，在 8091 端口[依次执行交易请求](ddd4j-quarkus-samples/TRADE.md#普通交易)。这个应用使用 H2，在本地确认支付，不调用外部支付渠道。

| 操作 | 预期结果 |
| --- | --- |
| 调价后查询订单 `A1` | 成交价仍为每盒 12.50 元，订单总额为 25 元（`grossAmountCent=2500`） |
| 用 `Idempotency-Key: pay-a1` 确认订单 `A1` 的 25 元支付 | 返回支付回执，记录 `paidTime` |
| 同一租户用相同的键、订单号和金额重试 | 返回首次回执，`paidTime` 不变 |
| 履约后重试，再查询订单 | 回执里的 `fulfillmentState` 仍为 `PENDING`，订单的当前状态为 `FULFILLED` |
| 换一个键再次确认支付 | 返回 HTTP 409 |

### 选择示例应用

[示例工程](ddd4j-quarkus-samples/README.md) 包含 13 个可独立运行的应用和 13 个共享模块。`layered` 演示订单状态流转，`panache` 和四个 MySQL 应用复用同一套商品交易规则。

| 想了解什么 | 可运行应用 | 默认端口 | 建议尝试 |
| --- | --- | --- | --- |
| 分层架构 | [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | 8080 | 按[快速开始](#quickstart)切换内存仓储与 Panache/H2 |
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

<a id="architecture"></a>

## Quarkus 如何装配订单仓储

在分层示例中，`POST /api/orders/{id}/pay` 由 [OrderResource](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) 接收。[OrderApplicationService](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) 加载订单、调用聚合，再保存结果并返回 DTO。

```java
public OrderDTO payOrder(Long orderId) {
    Order order = findRequired(orderId);
    order.pay();
    return orderMapper.toDTO(orderRepository.save(order));
}
```

[Order.pay()](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) 只允许 `CREATED` 状态的订单支付。支付成功后，聚合登记 `OrderPaidEvent`。在这个简化示例中，第二次支付会返回 HTTP 409。上面的交易示例则用幂等键识别重试。

```java
public void pay() {
    assertStatus(OrderStatus.CREATED, "only created order can be paid");
    this.status = OrderStatus.PAID;
    registerEvent(new OrderPaidEvent(id, orderNo));
}
```

应用服务只依赖 [OrderRepository](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) 接口。[LayeredSampleConfig](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) 用 CDI 生产者方法选择实现。启用 `panache` 配置后，Hibernate ORM 处于活动状态，应用会使用数据库仓储。

```java
@Produces
@Singleton
public OrderRepository orderRepository(
        @ConfigProperty(name = "quarkus.hibernate-orm.active") boolean active,
        OrderRepositoryImpl database) {
    return active ? database : new InMemoryOrderRepository();
}
```

[Panache 仓储](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) 在事务提交成功后发布进程内事件。若进程在提交与发布之间退出，事件可能丢失。需要持久化待投递事件时，参考[交易示例中的 Outbox](ddd4j-quarkus-samples/TRADE.md)。订单状态和 HTTP 响应的断言见 [LayeredOrderApplicationTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java)。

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

- **跨版本开发** · [版本选择](docs/VERSION_STRATEGY.md) · [两条维护线的兼容约定](docs/MAINTENANCE-PARITY.md) · [依赖维护指南](docs/DEPENDENCY-MAINTENANCE.md)
- **从示例开始** · [示例索引](ddd4j-quarkus-samples/README.md) · [鉴权迁移](docs/MIGRATION-auth-security-to-satoken.md)
- **构建与维护** · [Maven 4 与 Quarkus](docs/MAVEN4-QUARKUS-SETTINGS-WORKAROUND.md) · [依赖维护](docs/DEPENDENCY-MAINTENANCE.md) · [安全检查](docs/superpowers/specs/2026-12-17-security-gate.md)

[Security gate](.github/workflows/security.yml) 由 `master` 定时或手动调度两条维护线，逐条核对提交、扫描结果与报告摘要。 手动调度时，将 `expected_sha` 设为 `master` 的完整提交 SHA，还会检查 `feature/4.0.x` 与该提交的 Git 文件树是否相同。

<a id="contributing"></a>
<a id="p5-a-发布依赖与本地构建"></a>

### 参与贡献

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

如果本机 Maven 已配置快照仓库的只读权限，也可以直接执行以下命令。

```bash
export DDD4J_QUARKUS_CI_REPO="$(mktemp -d)"
./mvnw-quarkus -B -U -f .github/maven/ddd4j-remote-consumer/pom.xml \
  -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
  -Dmaven.resolver.transport=wagon dependency:go-offline
python3 -B ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py
./mvnw-quarkus -B -U -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" clean verify -DskipTests=false
python3 -B scripts/verify-test-reports.py --reject-skipped .
```

**构建说明**

- `master` 和 `feature/4.0.x` 使用 Maven 模型 `4.1.0`。Quarkus 测试启动时的工作区读取器仍需 `<modules>`，遇到 `Unrecognised tag: subprojects` 时请检查聚合 POM，并使用 `./mvnw-quarkus`。
- [Maven 配置流程](.github/actions/configure-maven/action.yml) 在默认分支和公开 PR 上从固定提交构建依赖。两条受保护的维护线使用 `MAVEN_SETTINGS_XML` 中的只读凭据下载已发布快照。请勿将凭据写入仓库、Issue 或构建日志。
- [日志检查](scripts/verify-quarkus-log.py) 检测 JaCoCo 插桩失败和 macOS 上的 Netty DNS 回退。R2DBC 示例为 Intel 与 Apple Silicon 提供原生解析器。

历史记录见 [P5-A](docs/superpowers/specs/2026-09-08-quarkus-production-extension-convergence-design.md#9-p5-a-本地完成证据2026-09-09) 与 [P5-B0](docs/P5-B0-LOCAL-VERIFICATION.md)。

</details>

### 许可证

DDD4J Quarkus 使用 [Apache License 2.0](LICENSE)。
