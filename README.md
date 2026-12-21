<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j"><img src="assets/ddd4j-logo-v2.png" alt="DDD4J" width="104"></a>
</p>

<h1 align="center">DDD4J Quarkus</h1>

<p align="center">
  <strong>在 Quarkus 中使用 DDD4J 的仓储、命令总线和领域事件</strong>
</p>

<p align="center">
  <a href="#versions"><img src="https://img.shields.io/badge/Language-Java-ED8B00" alt="Java"></a>
  <a href="#architecture"><img src="https://img.shields.io/badge/Quarkus-4695EB" alt="Quarkus"></a>
  <a href="#build"><img src="https://img.shields.io/badge/Build-Maven-A63232" alt="Maven"></a>
  <a href="https://www.apache.org/licenses/LICENSE-2.0"><img src="https://img.shields.io/badge/License-Apache%202.0-2563EB" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <a href="README.en.md">English</a> ·
  <a href="#quickstart">快速开始</a> ·
  <a href="#integration">接入项目</a> ·
  <a href="#samples">订单示例</a> ·
  <a href="#architecture">架构</a> ·
  <a href="#configuration">配置</a> ·
  <a href="#modules">模块</a> ·
  <a href="#versions">版本选择</a> ·
  <a href="#build">构建与测试</a> ·
  <a href="#docs">文档</a> ·
  <a href="#contributing">贡献</a>
</p>

**DDD4J Quarkus** 将 [DDD4J](https://github.com/ddd-4-java/ddd4j) 的领域模型接入 Quarkus。以订单为例，聚合决定订单能否支付或取消，应用服务通过仓储读写订单。用 CDI 为同一个仓储接口装配内存实现或 Panache 实现，切换存储时就能沿用同一套业务规则。

<p align="center">
  <img src="assets/ddd4j-quarkus-layers.zh-CN.svg" width="100%" alt="Quarkus 应用定义用例和事务，CDI 装配持久化与消息适配器，DDD4J 提供领域接口。">
</p>

第一次使用可以从[快速开始](#quickstart)入手。已有项目可直接[接入依赖](#integration)，或查看[订单示例](#samples)。

<a id="quickstart"></a>

## 快速开始 · 在 Quarkus 中处理一笔订单

在[分层订单示例](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) 中，已付款的订单可以取消，已发货的订单不能取消。下面用 REST 请求验证这条规则。默认使用内存仓储，运行时无需外部数据库或消息服务。

### 1. 构建示例

准备 Git、Bash、curl、Python 3 和根 POM 中 `java.version` 对应的 JDK。以下命令从 GitHub 获取完整示例。若已有检出，先确认 `ddd4j-quarkus-samples` 下有 `TRADE.md` 和 `ddd4j-quarkus-sample-layered`，再从根目录选择 Wrapper。

```bash
git clone https://github.com/ddd-4-java/ddd4j-quarkus.git
cd ddd4j-quarkus
mvn=./mvnw
if [ -x ./mvnw-quarkus ]; then mvn=./mvnw-quarkus; fi
```

任选一种方式构建分层与交易示例。后续构建命令在同一 Bash 终端运行，沿用 `mvn` 变量。

<details>
<summary>从 GitHub 和 Maven Central 构建，无需私有仓库账号</summary>

[构建脚本](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/scripts/install-public-snapshots.sh) 从固定提交构建 Easy4J 和 DDD4J，安装到临时 Maven 仓库，再由 Wrapper 构建并测试示例。[公开仓库配置](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/.github/maven/public-settings.xml) 仅在子 Shell 中生效。

```bash
(
  set -e
  unset MAVEN_SETTINGS_XML
  export RUNNER_TEMP="$(mktemp -d)"
  export DDD4J_QUARKUS_CI_REPO="$RUNNER_TEMP/m2"
  export MAVEN_ARGS="--settings=$PWD/.github/maven/public-settings.xml"
  bash scripts/install-public-snapshots.sh
  "$mvn" -B -ntp -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    -Dmaven.settings="$PWD/.github/maven/public-settings.xml" \
    -pl :ddd4j-quarkus-sample-layered,:ddd4j-quarkus-sample-panache -am clean verify -DskipTests=false
)
```

</details>

<details>
<summary>使用已配置的 DDD4J 快照仓库</summary>

```bash
"$mvn" -B -ntp -pl :ddd4j-quarkus-sample-layered,:ddd4j-quarkus-sample-panache -am clean verify -DskipTests=false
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

把 `orderNo` 改为 `Q-1002`，再运行一次，这次去掉 `/ship` 请求。取消会返回 **HTTP 200**，订单状态变为 `CANCELLED`。两次操作的区别就在 [Order.cancel()](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) 的状态检查。

<details>
<summary>换用 Panache 和 H2，重放同一组请求</summary>

按 `Ctrl+C` 停止应用，再用同一个运行包启动 H2 模式。

```bash
java -Dquarkus.profile=panache -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

[配置文件](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/resources/application.properties) 会启用 Hibernate ORM 和内存 H2。两种模式都会在进程退出后清空数据。同一次 H2 运行中重复下单请更换 `orderNo`。

</details>

<a id="integration"></a>

## 接入已有 Quarkus 应用

保留项目原有的父 POM 和 Quarkus 平台 BOM。在 `pom.xml` 中导入 [DDD4J Quarkus BOM](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-bom/pom.xml)，再按需选择模块。下面以 DDD 和 Panache 为例。

在应用的 `<properties>` 中设置 `ddd4j.quarkus.version`，值取自所选源码根 POM 的 `revision`。确保仓库能够解析对应制品。快速开始中的 `verify` 只负责构建和验证，如需安装本地制品，请在同一源码树执行 `"$mvn" -B -ntp -pl :ddd4j-quarkus-bom,:ddd4j-quarkus-ddd,:ddd4j-quarkus-data-panache -am install -DskipTests=false`。

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>io.ddd4j.quarkus</groupId>
      <artifactId>ddd4j-quarkus-bom</artifactId>
      <version>${ddd4j.quarkus.version}</version>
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

`ddd4j-quarkus-ddd` 提供 DDD、CQRS 和事件存储集成。使用其他持久化方案时可以省略 `ddd4j-quarkus-data-panache`。要运行上面的 REST 应用，请参考 [layered 的 POM](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/pom.xml)，它直接引入 `ddd4j-runtime-quarkus`，并配合 Panache、REST Jackson 和 H2 使用。

也可以继承 `io.ddd4j.quarkus:ddd4j-quarkus-parent`，在父坐标中直接填入同一版本，由父 POM 管理平台依赖和构建插件。

<a id="samples"></a>

## 订单示例 · 成交价与支付重试

顾客按每盒 12.50 元的价格订了两盒茶。下单后，商家把单价调到 15 元。这笔订单该收多少钱？如果顾客已付款，收银端却没收到响应，重试时会发生什么？

[启动独立的 Panache 交易应用](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md#构建和启动)，在 8091 端口[依次执行交易请求](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md#普通交易)。这个应用使用 H2，在本地确认支付，不调用外部支付渠道。

停止分层示例，从根目录执行以下命令。请使用隔离的内存库，启动前移除外部数据源覆盖，避免示例自动建表影响已有数据。

```bash
java -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-panache/target/quarkus-app/quarkus-run.jar
```

在另一个 Bash 终端创建商品、下单并调价。金额单位为分。`X-Tenant-Id` 仅供本地演示。

```bash
base=http://127.0.0.1:8091/api
trade_request() {
  curl -sS -w '\nHTTP %{http_code}\n' -H 'Content-Type: application/json' \
    -H 'X-Tenant-Id: east' "$@"
}

trade_request -X POST "$base/goods/tea" \
  -d '{"shopId":7,"spuName":"Tea","skuCode":"tea-a","skuName":"Single","salePriceCent":1250}'
trade_request "$base/goods/tea"
trade_request -X POST "$base/orders/A1" \
  -d '{"shopId":7,"items":[{"skuCode":"tea-a","quantity":2}]}'
trade_request -X PUT "$base/goods/tea/skus/prices" -d '{"prices":{"tea-a":1500}}'
trade_request "$base/orders/A1"
```

继续在同一终端验证支付。缺少幂等键返回 `400`，支付金额与订单不符返回 `409`。再检查等额重试和履约后的回执。

```bash
trade_request -X POST "$base/orders/A1/payment" -d '{"paidAmountCent":2500}'
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a1' -d '{"paidAmountCent":3000}'
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a1' -d '{"paidAmountCent":2500}'
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a1' -d '{"paidAmountCent":2500}'
trade_request -X POST "$base/orders/A1/fulfill"
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a1' -d '{"paidAmountCent":2500}'
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: another-key' -d '{"paidAmountCent":2500}'
trade_request "$base/orders/A1"
trade_request -X POST "$base/orders/A1/cancel"
curl -i -H 'X-Tenant-Id: west' "$base/orders/A1"
```

| 操作 | 预期结果 |
| --- | --- |
| 调价后查询订单 `A1` | 成交价仍为每盒 12.50 元，订单总额为 25 元（`grossAmountCent=2500`） |
| 用 `Idempotency-Key: pay-a1` 确认订单 `A1` 的 25 元支付 | 返回支付回执，记录 `paidTime` |
| 同一租户用相同的键、订单号和金额重试 | 返回首次回执，`paidTime` 不变 |
| 履约后重试，再查询订单 | 回执里的 `fulfillmentState` 仍为 `PENDING`，订单的当前状态为 `FULFILLED` |
| 换一个键再次确认支付 | 返回 HTTP 409 |

### 选择示例应用

以下是 [GitHub 示例工程](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/README.md) 中的应用。已有检出请先查看 `ddd4j-quarkus-samples/pom.xml` 确认已注册的模块。

| 想了解什么 | 可运行应用 | 默认端口 | 建议尝试 |
| --- | --- | --- | --- |
| 分层架构 | [layered](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | 8080 | 按[快速开始](#quickstart)切换内存仓储与 Panache/H2 |
| 商品交易 | [panache](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-panache) | 8091 | 修改商品价格后查询已下单的成交价 |
| CQRS | [cqrs](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-cqrs) | 8092 | 发出命令，比较执行投影前后的读模型 |
| 会话鉴权 | [satoken](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-satoken) · [shiro](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-shiro) | 8093 / 8094 | 用不同角色下单和发货，再注销并重试 |
| 原生 JWT | [jwt](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) | 8080 | 验证 Bearer 签名、角色权限与令牌撤销 |
| MySQL 同步访问 | [jpa](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-jpa) · [mybatis](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mybatis) · [mybatisplus](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mybatisplus) | 8095 / 8096 / 8097 | 对照实体锁、XML 映射和 MyBatis-Plus 拦截器 |
| MySQL 响应式访问 | [r2dbc](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-r2dbc) | 8098 | 跟踪连接、订阅取消和事务回滚 |
| 订单消息 | [mq-disruptor](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-disruptor) · [mq-kafka](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-kafka) · [mq-rabbitmq](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-rabbitmq) | 各 8080 | 比较进程内事件与通过 Broker 投递的消息 |

- [交易 HTTP 手册](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md) 给出请求顺序和预期结果。[MySQL 指南](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/STORES.md) 提供一同启动示例库和应用的脚本。
- Sa-Token 和 Shiro 默认运行完整交易，使用 [`-Pauth-lite`](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/README.md#认证应用的两种构建方式) 构建轻量认证包。JWT 在启动时设置 `DEMO_TRADE=false` 即可切换。
- [订单与消息指南](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ORDERS.md) 包含临时 Kafka 和 RabbitMQ 的启动方法。多个应用共用 8080 时，可用 `QUARKUS_HTTP_PORT` 指定不同端口。

<a id="architecture"></a>

## Quarkus 如何装配订单仓储

在分层示例中，`POST /api/orders/{id}/pay` 由 [OrderResource](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) 接收。[OrderApplicationService](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) 加载订单、调用聚合，再保存结果并返回 DTO。

```java
public OrderDTO payOrder(Long orderId) {
    Order order = findRequired(orderId);
    order.pay();
    return orderMapper.toDTO(orderRepository.save(order));
}
```

[Order.pay()](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) 只允许 `CREATED` 状态的订单支付。支付成功后，聚合登记 `OrderPaidEvent`。在这个简化示例中，第二次支付会返回 HTTP 409。上面的交易示例则用幂等键识别重试。

```java
public void pay() {
    assertStatus(OrderStatus.CREATED, "only created order can be paid");
    this.status = OrderStatus.PAID;
    registerEvent(new OrderPaidEvent(id, orderNo));
}
```

应用服务只依赖 [OrderRepository](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) 接口。[LayeredSampleConfig](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) 用 CDI 生产者方法选择实现。启用 `panache` 配置后，Hibernate ORM 处于活动状态，应用会使用数据库仓储。

```java
@Produces
@Singleton
public OrderRepository orderRepository(
        @ConfigProperty(name = "quarkus.hibernate-orm.active") boolean active,
        OrderRepositoryImpl database) {
    return active ? database : new InMemoryOrderRepository();
}
```

[Panache 仓储](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) 在事务提交成功后发布进程内事件。若进程在提交与发布之间退出，事件可能丢失。需要持久化待投递事件时，参考[交易示例中的 Outbox](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md)。订单状态和 HTTP 响应的断言见 [LayeredOrderApplicationTest](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java)。

<a id="configuration"></a>

## 应用配置

在 `src/main/resources/application.properties` 中配置已引入的模块。例如，下面的应用监听 8081 端口，并为 `ddd4j-quarkus-cache` 选择本地缓存。

```properties
quarkus.http.port=8081
ddd4j.cache.default-type=CAFFEINE
```

- **缓存** · [缓存配置](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheConfig.java) 默认使用 `CAFFEINE`，也支持 `GUAVA` 和 `HUTOOL`。[构建步骤](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheBuildItemProducer.java) 会校验类型，修改后需要重新构建。
- **原生 JWT** · [默认验证器](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-auth/ddd4j-quarkus-auth-jwt/src/main/java/io/ddd4j/quarkus/auth/jwt/Ddd4jJwtQuarkusConfig.java) 读取 `ddd4j.jwt.public-key`（Base64 编码的 X.509 RSA 公钥）、`ddd4j.jwt.issuer` 和 `ddd4j.jwt.audience`。需要令牌撤销时，提供自己的 `JwtVerifier`。示例的 [DemoTokens](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/src/main/java/io/ddd4j/quarkus/sample/jwt/DemoTokens.java) 将撤销记录保存在进程内。

<a id="modules"></a>

## Maven 模块

[DDD4J](https://github.com/ddd-4-java/ddd4j) 的 `io.ddd4j:ddd4j-runtime-quarkus` 提供 CDI、CQRS 和事件存储的通用运行时绑定。本仓提供 Quarkus 集成模块与示例。使用 Spring Boot 的项目可参考 [DDD4J Boot](https://github.com/ddd-4-java/ddd4j-boot)。

| 模块 | 用途 |
| --- | --- |
| [dependencies](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-dependencies) · [bom](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-bom) · [parent](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-parent) | 管理平台依赖、业务项目可导入的模块版本和构建插件 |
| [ddd](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-ddd) · [web](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-web) | 接入 DDD、CQRS、事件存储与 Web 健康检查 |
| [data](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-data) · [cache](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-cache) | JPA、Panache、事件存储、数据权限、加密、审计与缓存配置 |
| [auth](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-auth) | 每个应用只接入一种身份认证方案，可选 Sa-Token、Shiro 或原生 JWT |
| [mq](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-mq) | 消息核心、Broker 适配器和集成测试设施 |
| [extensions](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-extensions) | 参数校验、Jackson、Excel、许可证、Testcontainers 等扩展 |

<a id="versions"></a>

## 版本选择与兼容性

从[维护分支](https://github.com/ddd-4-java/ddd4j-quarkus/branches)选择适合应用的源码。分支名标识 DDD4J Quarkus 的维护线，Quarkus 平台和 DDD4J 的版本分别由 POM 管理。

| 需要确认 | 检查位置 |
| --- | --- |
| JDK 与适配器版本 | 根 `pom.xml` 的 `java.version`、`revision` |
| Quarkus 与领域运行时 | `ddd4j-quarkus-dependencies/pom.xml` 的 `quarkus-bom.version`、`ddd4j.version` |
| 构建工具 | 优先使用仓库提供的 `./mvnw-quarkus` 加载兼容配置，其他分支使用 `./mvnw` |
| 可用示例 | `ddd4j-quarkus-samples/pom.xml` 的聚合清单与各示例的运行说明 |

<a id="build"></a>

## 构建与测试

完整验证需要 Docker、Python 3 和可解析上游依赖的 Maven 配置。以下命令还会核对测试报告，遇到跳过的测试会返回失败。

```bash
mvn=./mvnw
if [ -x ./mvnw-quarkus ]; then mvn=./mvnw-quarkus; fi
"$mvn" -B -ntp clean verify -DskipTests=false &&
  python3 -B scripts/verify-test-reports.py --reject-skipped .
```

<details>
<summary>从空 Maven 仓库执行完整验证</summary>

公开构建使用隔离的 Maven 仓库。脚本先从固定源码提交构建上游依赖，再验证下游消费和 BOM 版本选择。

```bash
(
  set -e
  unset MAVEN_SETTINGS_XML
  export RUNNER_TEMP="$(mktemp -d)"
  export DDD4J_QUARKUS_CI_REPO="$RUNNER_TEMP/m2"
  export MAVEN_ARGS="--settings=$PWD/.github/maven/public-settings.xml"
  bash scripts/install-public-snapshots.sh
  "$mvn" -B -U -f .github/maven/ddd4j-remote-consumer/pom.xml \
    -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    -Dmaven.resolver.transport=wagon dependency:go-offline
  python3 -B ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py
  "$mvn" -B -U -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" -Dmaven.settings="$PWD/.github/maven/public-settings.xml" clean verify -DskipTests=false
  python3 -B scripts/verify-test-reports.py --reject-skipped .
)
```

</details>

<a id="docs"></a>

## 文档与社区

[示例索引](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/README.md) · [交易接口](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md) · [MySQL 与持久化](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/STORES.md) · [订单消息](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ORDERS.md) · [持续集成](https://github.com/ddd-4-java/ddd4j-quarkus/actions)

**跨版本开发** · [版本选择](docs/VERSION_STRATEGY.md) · [两条维护线的兼容约定](docs/MAINTENANCE-PARITY.md) · [依赖维护指南](docs/DEPENDENCY-MAINTENANCE.md) · [项目许可证](LICENSE)

<a id="contributing"></a>
<a id="p5-a-发布依赖与本地构建"></a>

### 参与贡献

欢迎通过 [Issues](https://github.com/ddd-4-java/ddd4j-quarkus/issues) 提交可复现的问题或讨论设计。提交 Pull Request 前，请阅读[贡献指南](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/CONTRIBUTING.md)，为改动补充测试，并注明使用的分支、JDK 和复现命令。

### 许可证

DDD4J Quarkus 使用 [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)。
