<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j"><img src="assets/ddd4j-logo-v2.png" alt="DDD4J" width="104"></a>
</p>

<h1 align="center">DDD4J Quarkus</h1>

<p align="center">
  <strong>Use DDD4J repositories, the command bus and domain events in Quarkus.</strong>
</p>

<p align="center">
  <a href="#versions"><img src="https://img.shields.io/badge/Language-Java-ED8B00" alt="Java"></a>
  <a href="#architecture"><img src="https://img.shields.io/badge/Quarkus-4695EB" alt="Quarkus"></a>
  <a href="#build"><img src="https://img.shields.io/badge/Build-Maven-A63232" alt="Maven"></a>
  <a href="https://www.apache.org/licenses/LICENSE-2.0"><img src="https://img.shields.io/badge/License-Apache%202.0-2563EB" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <a href="README.md">简体中文</a> ·
  <a href="#quickstart">Quickstart</a> ·
  <a href="#integration">Integration</a> ·
  <a href="#samples">Orders</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#configuration">Configuration</a> ·
  <a href="#modules">Modules</a> ·
  <a href="#versions">Compatibility</a> ·
  <a href="#build">Build and test</a> ·
  <a href="#docs">Docs</a> ·
  <a href="#contributing">Contributing</a>
</p>

**DDD4J Quarkus** brings [DDD4J](https://github.com/ddd-4-java/ddd4j) domain models to Quarkus. In the order example, the aggregate decides when an order can be paid for or cancelled. The application service loads and saves orders through a repository. CDI lets you switch between an in-memory implementation and Panache without changing the business rules.

<p align="center">
  <img src="assets/ddd4j-quarkus-layers.svg" width="100%" alt="Quarkus defines use cases and transactions. CDI wires storage and messaging adapters to DDD4J domain interfaces.">
</p>

Start with the [quickstart](#quickstart), [add the dependencies](#integration) to an existing application or explore the [order examples](#samples).

<a id="quickstart"></a>

## Quick start · Process an order in Quarkus

The [layered example](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) lets a buyer cancel a paid order until it ships. Try the rule through the REST API. The app starts with an in-memory repository and needs no external database or message broker.

### 1. Build the example

Use Git, Bash, curl, Python 3 and the JDK specified by `java.version` in the root POM. The commands below fetch the complete examples from GitHub. If you have a checkout already, check for `TRADE.md` and `ddd4j-quarkus-sample-layered` under `ddd4j-quarkus-samples`, then select the wrapper at the repository root.

```bash
git clone https://github.com/ddd-4-java/ddd4j-quarkus.git
cd ddd4j-quarkus
mvn=./mvnw
if [ -x ./mvnw-quarkus ]; then mvn=./mvnw-quarkus; fi
```

Choose one method to build both the layered and trade applications. Run the remaining build commands in the same Bash session to keep the `mvn` variable.

<details>
<summary>Build from GitHub and Maven Central without private credentials</summary>

The [bootstrap script](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/scripts/install-public-snapshots.sh) builds pinned revisions of Easy4J and DDD4J in a temporary Maven repository. The wrapper then builds and tests the example. The [public Maven settings](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/.github/maven/public-settings.xml) apply only inside the subshell.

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
<summary>Build with your configured DDD4J snapshot repository</summary>

```bash
"$mvn" -B -ntp -pl :ddd4j-quarkus-sample-layered,:ddd4j-quarkus-sample-panache -am clean verify -DskipTests=false
```

</details>

### 2. Start the application

Start the application from the repository root. Keep the entire `quarkus-app` directory together.

```bash
java -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

Open `http://127.0.0.1:8080/hello`. The `data` field should read `ddd4j-quarkus`.

### 3. Try to cancel the order after it ships

Open a second terminal. Create the order and capture its ID from `data.id`.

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

Follow `data.status` from `CREATED` to `PAID` to `SHIPPED`. The cancellation returns **HTTP 409** with `shipped order cannot be cancelled`. The final GET confirms the order is still `SHIPPED`.

Change `orderNo` to `Q-1002` and run the requests again, omitting `/ship`. Cancellation now returns **HTTP 200** and the order becomes `CANCELLED`. See [Order.cancel()](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) for the rule that allows it.

<details>
<summary>Replay the requests with Panache and H2</summary>

Press `Ctrl+C` to stop the app. Start the same build with the Panache profile.

```bash
java -Dquarkus.profile=panache -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

The [profile configuration](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/resources/application.properties) enables Hibernate ORM and an in-memory H2 database. Both modes discard orders when the process exits. Use a different `orderNo` for each new order in the same H2 session.

</details>

<a id="integration"></a>

## Add DDD4J to an existing Quarkus application

Keep your parent POM and Quarkus platform BOM. Import the [DDD4J Quarkus BOM](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-bom/pom.xml) into your `pom.xml` and select the modules you need. This example adds DDD and Panache.

Set `ddd4j.quarkus.version` in your application’s `<properties>` to the `revision` from the selected source tree’s root POM. Configure Maven to resolve those artifacts. The quickstart runs `verify`. For a local installation, run `"$mvn" -B -ntp -pl :ddd4j-quarkus-bom,:ddd4j-quarkus-ddd,:ddd4j-quarkus-data-panache -am install -DskipTests=false` in that tree.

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

`ddd4j-quarkus-ddd` integrates DDD, CQRS and event storage. Omit `ddd4j-quarkus-data-panache` if you use another persistence provider. For a runnable REST application, see the [layered example POM](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/pom.xml). It uses `ddd4j-runtime-quarkus` directly, along with Panache, REST Jackson and H2.

Alternatively, inherit `io.ddd4j.quarkus:ddd4j-quarkus-parent` and use that same revision directly in the parent coordinates. The parent manages platform dependencies and build plugins.

<a id="samples"></a>

## Order examples · Price changes and payment retries

A customer orders two boxes of tea at ¥12.50 each. The merchant raises the price to ¥15.00. After the customer pays, the checkout request times out. What should the order cost, and how can the client confirm that the payment went through?

[Start the standalone Panache application](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md#构建和启动) and [run the checkout requests](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md#普通交易) on port 8091. This application uses H2 and confirms payments locally without calling a payment provider.

Stop the layered app and run these commands at the repository root. Use the isolated in-memory database and remove external data source overrides before startup. The example creates tables automatically.

```bash
java -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-panache/target/quarkus-app/quarkus-run.jar
```

In another Bash session, create the product, place an order and change the price. Amounts are in cents. Use the `X-Tenant-Id` header only in this local demo.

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

Continue in the same terminal. A missing idempotency key returns `400` and an incorrect amount returns `409`. Then compare the receipts from identical retries before and after fulfillment.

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

| Action | Expected result |
| --- | --- |
| Fetch order `A1` after the price change | The order retains the original price of ¥12.50 per box and totals ¥25.00 (`grossAmountCent=2500`) |
| Confirm the ¥25.00 payment for `A1` with `Idempotency-Key: pay-a1` | The receipt includes a `paidTime` timestamp |
| Retry with the same tenant, key, order and amount | The API returns the original receipt with the same `paidTime` |
| Retry after fulfillment, then fetch the order | The receipt still shows `fulfillmentState=PENDING`. The order now shows `FULFILLED` |
| Confirm the payment again with a different key | HTTP 409 |

### Choose an example

The applications below come from the [GitHub examples](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/README.md). For an existing checkout, check the registered modules in `ddd4j-quarkus-samples/pom.xml`.

| Topic | Application | Default port | Try it |
| --- | --- | --- | --- |
| Layered architecture | [layered](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | 8080 | Follow the [quick start](#quickstart) to switch from memory to Panache with H2 |
| Commerce | [panache](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-panache) | 8091 | Change a product price and check the price on an existing order |
| CQRS | [cqrs](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-cqrs) | 8092 | Send a command and compare the read model before and after projection |
| Session authentication | [satoken](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-satoken) · [shiro](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-shiro) | 8093 / 8094 | Place and ship orders as different users, then sign out and retry |
| Native JWT | [jwt](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) | 8080 | Verify bearer token signatures, role checks, and revocation |
| Blocking MySQL access | [jpa](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-jpa) · [mybatis](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mybatis) · [mybatisplus](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mybatisplus) | 8095 / 8096 / 8097 | Compare entity locking, XML mappings, and MyBatis-Plus interceptors |
| Reactive MySQL access | [r2dbc](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-r2dbc) | 8098 | Trace connection handling, cancellation, and rollback |
| Order messages | [mq-disruptor](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-disruptor) · [mq-kafka](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-kafka) · [mq-rabbitmq](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-rabbitmq) | 8080 each | Compare in-process delivery with messages sent through a broker |

- The [commerce API walkthrough](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md) covers requests and expected responses. The [MySQL guide](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/STORES.md) includes scripts that start both the database and the app.
- Sa-Token and Shiro run the full commerce flow by default. Build with [`-Pauth-lite`](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/README.md#认证应用的两种构建方式) for authentication alone. For JWT, set `DEMO_TRADE=false` at startup.
- The [orders and messaging guide](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ORDERS.md) shows how to start temporary Kafka and RabbitMQ brokers. Set `QUARKUS_HTTP_PORT` to avoid port conflicts when running several examples.

<a id="architecture"></a>

## How Quarkus wires the order repository

In the layered example, [OrderResource](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) handles `POST /api/orders/{id}/pay`. [OrderApplicationService](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) loads the order, calls the aggregate, saves the result and returns a DTO.

```java
public OrderDTO payOrder(Long orderId) {
    Order order = findRequired(orderId);
    order.pay();
    return orderMapper.toDTO(orderRepository.save(order));
}
```

[Order.pay()](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) requires the order to be in the `CREATED` state. It registers an `OrderPaidEvent` when payment succeeds. A second payment returns HTTP 409 in this basic example. The checkout example above recognizes retries by their idempotency key.

```java
public void pay() {
    assertStatus(OrderStatus.CREATED, "only created order can be paid");
    this.status = OrderStatus.PAID;
    registerEvent(new OrderPaidEvent(id, orderNo));
}
```

The service depends on the [OrderRepository](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) interface. A CDI producer in [LayeredSampleConfig](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) selects the implementation. The `panache` profile activates Hibernate ORM, so the producer returns the database repository.

```java
@Produces
@Singleton
public OrderRepository orderRepository(
        @ConfigProperty(name = "quarkus.hibernate-orm.active") boolean active,
        OrderRepositoryImpl database) {
    return active ? database : new InMemoryOrderRepository();
}
```

The [Panache repository](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) publishes events in process after a successful commit. A crash between commit and publication can lose an event. See the [checkout outbox](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md) for durable delivery records and [LayeredOrderApplicationTest](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java) for order state and HTTP assertions.

<a id="configuration"></a>

## Application configuration

Configure the modules you use in `src/main/resources/application.properties`. This example listens on port 8081 and selects a local cache for `ddd4j-quarkus-cache`.

```properties
quarkus.http.port=8081
ddd4j.cache.default-type=CAFFEINE
```

- **Cache** · The [cache configuration](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheConfig.java) defaults to `CAFFEINE` and also accepts `GUAVA` and `HUTOOL`. The [build step](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheBuildItemProducer.java) validates this setting. Rebuild after changing it.
- **Native JWT** · The [default verifier](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-auth/ddd4j-quarkus-auth-jwt/src/main/java/io/ddd4j/quarkus/auth/jwt/Ddd4jJwtQuarkusConfig.java) reads `ddd4j.jwt.public-key` (a Base64-encoded X.509 RSA public key), `ddd4j.jwt.issuer`, and `ddd4j.jwt.audience`. Supply your own `JwtVerifier` to check revocation. The example’s [DemoTokens](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/src/main/java/io/ddd4j/quarkus/sample/jwt/DemoTokens.java) stores revoked token IDs in memory.

<a id="modules"></a>

## Maven modules

[DDD4J](https://github.com/ddd-4-java/ddd4j) provides the shared CDI, CQRS, and event store bindings in `io.ddd4j:ddd4j-runtime-quarkus`. This repository contains the Quarkus integration modules and examples. For Spring Boot applications, see [DDD4J Boot](https://github.com/ddd-4-java/ddd4j-boot).

| Module | Purpose |
| --- | --- |
| [dependencies](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-dependencies) · [bom](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-bom) · [parent](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-parent) | Platform dependencies, module versions for consumers, and build plugins |
| [ddd](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-ddd) · [web](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-web) | DDD, CQRS, event store integration, and web health checks |
| [data](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-data) · [cache](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-cache) | JPA, Panache, event storage, data access policies, encryption, auditing, and cache configuration |
| [auth](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-auth) | Choose one adapter per application from Sa-Token, Shiro, and native JWT |
| [mq](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-mq) | Messaging APIs, broker adapters, and integration test fixtures |
| [extensions](https://github.com/ddd-4-java/ddd4j-quarkus/tree/HEAD/ddd4j-quarkus-extensions) | Validation, Jackson, Excel, license checks, Testcontainers, and other extensions |

<a id="versions"></a>

## Choosing a compatible branch

Choose a [maintenance branch](https://github.com/ddd-4-java/ddd4j-quarkus/branches) for your application. Branch names identify DDD4J Quarkus release lines. The POM manages the Quarkus platform and DDD4J versions separately.

| Check | Where to look |
| --- | --- |
| JDK and adapter version | `java.version` and `revision` in the root `pom.xml` |
| Quarkus and domain runtime | `quarkus-bom.version` and `ddd4j.version` in `ddd4j-quarkus-dependencies/pom.xml` |
| Build tool | Use `./mvnw-quarkus` when available to load compatibility settings. Otherwise use `./mvnw`. |
| Applications | Aggregated modules in `ddd4j-quarkus-samples/pom.xml` and the corresponding guides |

<a id="build"></a>

## Build and test

Full verification requires Docker, Python 3 and Maven access to upstream dependencies. The report check fails on skipped tests.

```bash
mvn=./mvnw
if [ -x ./mvnw-quarkus ]; then mvn=./mvnw-quarkus; fi
"$mvn" -B -ntp clean verify -DskipTests=false &&
  python3 -B scripts/verify-test-reports.py --reject-skipped .
```

<details>
<summary>Run the full build with an empty Maven repository</summary>

The public build uses an isolated Maven repository. It builds upstream dependencies from pinned source revisions before checking downstream resolution and BOM version selection.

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

## Documentation and community

[Examples](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/README.md) · [Trade API](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/TRADE.md) · [MySQL and persistence](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/STORES.md) · [Order messaging](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/ddd4j-quarkus-samples/ORDERS.md) · [Continuous integration](https://github.com/ddd-4-java/ddd4j-quarkus/actions)

**Cross-version development** · [Version policy](docs/VERSION_STRATEGY.md) · [Compatible APIs, events and builds](docs/MAINTENANCE-PARITY.md#english) · [Dependency maintenance](docs/DEPENDENCY-MAINTENANCE.md) · [Project license](LICENSE)

<a id="contributing"></a>
<a id="p5-a-发布依赖与本地构建"></a>

### How to contribute

Open an [issue](https://github.com/ddd-4-java/ddd4j-quarkus/issues) to report a reproducible bug or discuss a design. Before opening a pull request, read the [contributing guide](https://github.com/ddd-4-java/ddd4j-quarkus/blob/HEAD/CONTRIBUTING.md), add tests for your change, and include the branch, JDK, and commands needed to reproduce the behavior.

### License

DDD4J Quarkus is licensed under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
