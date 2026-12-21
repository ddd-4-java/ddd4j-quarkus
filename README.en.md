<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus"><img src="docs/assets/branding/ddd4j-quarkus-logo-v1.png" width="104" alt="DDD4J Quarkus"></a>
</p>

<h1 align="center">DDD4J Quarkus</h1>

<p align="center">
  <strong>DDD4J repositories, command dispatch and domain events for Quarkus</strong>
</p>

<p align="center">
  <a href="pom.xml"><img src="https://img.shields.io/badge/Java-21-ED8B00" alt="Java 21"></a>
  <a href="ddd4j-quarkus-dependencies/pom.xml"><img src="https://img.shields.io/badge/Quarkus-3.40.2.1-4695EB" alt="Quarkus 3.40.2.1"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml?query=branch%3Amaster"><img src="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml/badge.svg?branch=master" alt="CI · master"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml?query=branch%3Afeature%2F4.0.x"><img src="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml/badge.svg?branch=feature%2F4.0.x" alt="CI · feature/4.0.x"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-2563EB" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <a href="README.md">简体中文</a> ·
  <a href="#quickstart">Quick start</a> ·
  <a href="#integration">Integration</a> ·
  <a href="#samples">Examples</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#configuration">Configuration</a> ·
  <a href="#modules">Modules</a> ·
  <a href="#versions">Versions</a> ·
  <a href="#docs">Docs</a> ·
  <a href="#contributing">Contributing</a>
</p>

**DDD4J Quarkus** brings [DDD4J](https://github.com/ddd-4-java/ddd4j) domain models to Quarkus. In the order example, the aggregate decides when an order can be paid for or cancelled. The application service loads and saves orders through a repository. CDI lets you switch between an in-memory implementation and Panache without changing the business rules.

<p align="center">
  <img src="assets/ddd4j-quarkus-layers.svg" width="100%" alt="The Quarkus application defines use cases and transaction boundaries. DDD4J Quarkus wires adapters through CDI. DDD4J supplies aggregates, repository interfaces, commands and domain events.">
</p>

**Branches** · `master` and `feature/4.0.x` · Quarkus 3.40.2.1 · JDK 21 · DDD4J 3.0.x · [Other versions](#versions)

Already using Quarkus? [Add the dependencies](#integration). To see how to retry a payment after a timeout, explore the [checkout example](#samples).

<a id="quickstart"></a>

## Quick start · Process an order in Quarkus

The [layered example](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) lets a buyer cancel a paid order until it ships. Try the rule through the REST API. The app starts with an in-memory repository and needs no external database or message broker.

### 1. Build the example

You’ll need JDK 21, Git, Bash, curl 7.71+ and Python 3. The repository includes the Maven Wrapper.

```bash
git clone --branch master https://github.com/ddd-4-java/ddd4j-quarkus.git
cd ddd4j-quarkus
```

Choose one of the following builds from the repository root. The first option works with public sources alone.

<details>
<summary>Build from GitHub and Maven Central without private credentials</summary>

The [bootstrap script](scripts/install-public-snapshots.sh) builds pinned revisions of Easy4J and DDD4J in a temporary Maven repository. The wrapper then builds and tests the example. The [public Maven settings](.github/maven/public-settings.xml) apply only inside the subshell.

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
<summary>Build with your configured DDD4J snapshot repository</summary>

```bash
./mvnw-quarkus -B -ntp -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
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

Change `orderNo` to `Q-1002` and run the requests again, omitting `/ship`. Cancellation now returns **HTTP 200** and the order becomes `CANCELLED`. See [Order.cancel()](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) for the rule that allows it.

<details>
<summary>Replay the requests with Panache and H2</summary>

Press `Ctrl+C` to stop the app. Start the same build with the Panache profile.

```bash
java -Dquarkus.profile=panache -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

The [profile configuration](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/resources/application.properties) enables Hibernate ORM and an in-memory H2 database. Both modes discard orders when the process exits. Use a different `orderNo` for each new order in the same H2 session.

</details>

<a id="integration"></a>

## Add DDD4J to an existing Quarkus application

Keep your parent POM and Quarkus platform BOM. Import the [DDD4J Quarkus BOM](ddd4j-quarkus-bom/pom.xml) into your `pom.xml` and select the modules you need. This example adds DDD and Panache.

Your Maven repository must provide `4.0.x.20260630-SNAPSHOT` for this branch. The quick start runs `verify` to build and test the example and its dependencies. It does not install the modules in your local Maven repository.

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

`ddd4j-quarkus-ddd` integrates DDD, CQRS and event storage. Omit `ddd4j-quarkus-data-panache` if you use another persistence provider. For a runnable REST application, see the [layered example POM](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/pom.xml). It uses `ddd4j-runtime-quarkus` directly, along with Panache, REST Jackson and H2.

<details>
<summary>Use the DDD4J Quarkus parent POM for a new application</summary>

[ddd4j-quarkus-parent](ddd4j-quarkus-parent/pom.xml) manages both BOMs and the build plugins. Declare the modules you need under `<dependencies>`.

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

## Order examples · Price changes and payment retries

A customer orders two boxes of tea at ¥12.50 each. The merchant raises the price to ¥15.00. After the customer pays, the checkout request times out. What should the order cost, and how can the client confirm that the payment went through?

[Start the standalone Panache application](ddd4j-quarkus-samples/TRADE.md#构建和启动) and [run the checkout requests](ddd4j-quarkus-samples/TRADE.md#普通交易) on port 8091. This application uses H2 and confirms payments locally without calling a payment provider.

| Action | Expected result |
| --- | --- |
| Fetch order `A1` after the price change | The order retains the original price of ¥12.50 per box and totals ¥25.00 (`grossAmountCent=2500`) |
| Confirm the ¥25.00 payment for `A1` with `Idempotency-Key: pay-a1` | The receipt includes a `paidTime` timestamp |
| Retry with the same tenant, key, order and amount | The API returns the original receipt with the same `paidTime` |
| Retry after fulfillment, then fetch the order | The receipt still shows `fulfillmentState=PENDING`. The order now shows `FULFILLED` |
| Confirm the payment again with a different key | HTTP 409 |

### Choose an example

The [examples](ddd4j-quarkus-samples/README.md) include 13 runnable applications and 13 shared modules. Use `layered` to explore order state transitions. The `panache` example and the four MySQL applications share the same checkout rules.

| Topic | Application | Default port | Try it |
| --- | --- | --- | --- |
| Layered architecture | [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | 8080 | Follow the [quick start](#quickstart) to switch from memory to Panache with H2 |
| Commerce | [panache](ddd4j-quarkus-samples/ddd4j-quarkus-sample-panache) | 8091 | Change a product price and check the price on an existing order |
| CQRS | [cqrs](ddd4j-quarkus-samples/ddd4j-quarkus-sample-cqrs) | 8092 | Send a command and compare the read model before and after projection |
| Session authentication | [satoken](ddd4j-quarkus-samples/ddd4j-quarkus-sample-satoken) · [shiro](ddd4j-quarkus-samples/ddd4j-quarkus-sample-shiro) | 8093 / 8094 | Place and ship orders as different users, then sign out and retry |
| Native JWT | [jwt](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) | 8080 | Verify bearer token signatures, role checks, and revocation |
| Blocking MySQL access | [jpa](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jpa) · [mybatis](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mybatis) · [mybatisplus](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mybatisplus) | 8095 / 8096 / 8097 | Compare entity locking, XML mappings, and MyBatis-Plus interceptors |
| Reactive MySQL access | [r2dbc](ddd4j-quarkus-samples/ddd4j-quarkus-sample-r2dbc) | 8098 | Trace connection handling, cancellation, and rollback |
| Order messages | [mq-disruptor](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-disruptor) · [mq-kafka](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-kafka) · [mq-rabbitmq](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-rabbitmq) | 8080 each | Compare in-process delivery with messages sent through a broker |

- The [commerce API walkthrough](ddd4j-quarkus-samples/TRADE.md) covers requests and expected responses. The [MySQL guide](ddd4j-quarkus-samples/STORES.md) includes scripts that start both the database and the app.
- Sa-Token and Shiro run the full commerce flow by default. Build with [`-Pauth-lite`](ddd4j-quarkus-samples/README.md#认证应用的两种构建方式) for authentication alone. For JWT, set `DEMO_TRADE=false` at startup.
- The [orders and messaging guide](ddd4j-quarkus-samples/ORDERS.md) shows how to start temporary Kafka and RabbitMQ brokers. Set `QUARKUS_HTTP_PORT` to avoid port conflicts when running several examples.

<a id="architecture"></a>

## How Quarkus wires the order repository

In the layered example, [OrderResource](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) handles `POST /api/orders/{id}/pay`. [OrderApplicationService](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) loads the order, calls the aggregate, saves the result and returns a DTO.

```java
public OrderDTO payOrder(Long orderId) {
    Order order = findRequired(orderId);
    order.pay();
    return orderMapper.toDTO(orderRepository.save(order));
}
```

[Order.pay()](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) requires the order to be in the `CREATED` state. It registers an `OrderPaidEvent` when payment succeeds. A second payment returns HTTP 409 in this basic example. The checkout example above recognizes retries by their idempotency key.

```java
public void pay() {
    assertStatus(OrderStatus.CREATED, "only created order can be paid");
    this.status = OrderStatus.PAID;
    registerEvent(new OrderPaidEvent(id, orderNo));
}
```

The service depends on the [OrderRepository](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) interface. A CDI producer in [LayeredSampleConfig](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) selects the implementation. The `panache` profile activates Hibernate ORM, so the producer returns the database repository.

```java
@Produces
@Singleton
public OrderRepository orderRepository(
        @ConfigProperty(name = "quarkus.hibernate-orm.active") boolean active,
        OrderRepositoryImpl database) {
    return active ? database : new InMemoryOrderRepository();
}
```

The [Panache repository](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) publishes events in process after a successful commit. A crash between commit and publication can lose an event. See the [checkout outbox](ddd4j-quarkus-samples/TRADE.md) for durable delivery records and [LayeredOrderApplicationTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java) for order state and HTTP assertions.

<a id="configuration"></a>

## Application configuration

Configure the modules you use in `src/main/resources/application.properties`. This example listens on port 8081 and selects a local cache for `ddd4j-quarkus-cache`.

```properties
quarkus.http.port=8081
ddd4j.cache.default-type=CAFFEINE
```

- **Cache** · The [cache configuration](ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheConfig.java) defaults to `CAFFEINE` and also accepts `GUAVA` and `HUTOOL`. The [build step](ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheBuildItemProducer.java) validates this setting. Rebuild after changing it.
- **Native JWT** · The [default verifier](ddd4j-quarkus-auth/ddd4j-quarkus-auth-jwt/src/main/java/io/ddd4j/quarkus/auth/jwt/Ddd4jJwtQuarkusConfig.java) reads `ddd4j.jwt.public-key` (a Base64-encoded X.509 RSA public key), `ddd4j.jwt.issuer`, and `ddd4j.jwt.audience`. Supply your own `JwtVerifier` to check revocation. The example’s [DemoTokens](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/src/main/java/io/ddd4j/quarkus/sample/jwt/DemoTokens.java) stores revoked token IDs in memory.

<a id="modules"></a>

## Maven modules

[DDD4J](https://github.com/ddd-4-java/ddd4j) provides the shared CDI, CQRS, and event store bindings in `io.ddd4j:ddd4j-runtime-quarkus`. This repository contains the Quarkus integration modules and examples. For Spring Boot applications, see [DDD4J Boot](https://github.com/ddd-4-java/ddd4j-boot).

| Module | Purpose |
| --- | --- |
| [dependencies](ddd4j-quarkus-dependencies) · [bom](ddd4j-quarkus-bom) · [parent](ddd4j-quarkus-parent) | Platform dependencies, module versions for consumers, and build plugins |
| [ddd](ddd4j-quarkus-ddd) · [web](ddd4j-quarkus-web) | DDD, CQRS, event store integration, and web health checks |
| [data](ddd4j-quarkus-data) · [cache](ddd4j-quarkus-cache) | JPA, Panache, event storage, data access policies, encryption, auditing, and cache configuration |
| [auth](ddd4j-quarkus-auth) | Choose one adapter per application from Sa-Token, Shiro, and native JWT |
| [mq](ddd4j-quarkus-mq) | Messaging APIs, broker adapters, and integration test fixtures |
| [extensions](ddd4j-quarkus-extensions) | Validation, Jackson, Excel, license checks, Testcontainers, and other extensions |

The [RocketMQ module](ddd4j-quarkus-mq/ddd4j-quarkus-mq-rocketmq) bundles its isolated logging implementation. Add the [Testcontainers extension](ddd4j-quarkus-extensions/ddd4j-quarkus-extension-testcontainers) with `test` scope for Docker Java and HttpClient 5 compatibility. The [MQ test module](ddd4j-quarkus-mq/ddd4j-quarkus-mq-testcontainers) manages broker containers.

<a id="versions"></a>

## Version compatibility

| Branch | JDK | Maven Wrapper | Quarkus | DDD4J |
| --- | --- | --- | --- | --- |
| [feature/4.0.x](https://github.com/ddd-4-java/ddd4j-quarkus/tree/feature/4.0.x) | 21 | `./mvnw-quarkus` · 4.0.0-rc-6 | 3.40.2.1 | 3.0.x |
| [feature/3.3.x](https://github.com/ddd-4-java/ddd4j-quarkus/tree/feature/3.3.x) | 17 / 21 | `./mvnw` · 3.9.16 | 3.40.2.1 | 2.0.x |

Branch names track DDD4J Quarkus releases. Both branches use Quarkus 3. See the [BOM](ddd4j-quarkus-bom/pom.xml) for the exact snapshot version on this branch.

<a id="docs"></a>

## Documentation and community

- **Cross-version development** · [Version policy](docs/VERSION_STRATEGY.md) · [Compatible APIs, events and builds](docs/MAINTENANCE-PARITY.md#english) · [Dependency maintenance](docs/DEPENDENCY-MAINTENANCE.md)
- **Explore the examples** · [Example guides](ddd4j-quarkus-samples/README.md) · [Authentication migration](docs/MIGRATION-auth-security-to-satoken.md)
- **Build and maintain** · [Maven 4 and Quarkus](docs/MAVEN4-QUARKUS-SETTINGS-WORKAROUND.md) · [Dependency maintenance](docs/DEPENDENCY-MAINTENANCE.md) · [Security checks](docs/superpowers/specs/2026-12-17-security-gate.md)

On `master`, the [Security gate](.github/workflows/security.yml) runs on a schedule or by manual dispatch. It checks the commit, scan result, and report digest for each maintenance branch. When dispatching manually, set `expected_sha` to the full `master` commit ID to require an identical Git tree on `feature/4.0.x`.

<a id="contributing"></a>
<a id="p5-a-发布依赖与本地构建"></a>

### How to contribute

Open an [issue](https://github.com/ddd-4-java/ddd4j-quarkus/issues) to report a reproducible bug or discuss a design. Before opening a pull request, read the [contributing guide](CONTRIBUTING.md), add tests for your change, and include the branch, JDK, and commands needed to reproduce the behavior.

<details>
<summary>Run the full build with an empty Maven repository</summary>

Start Docker first. Both `master` and public pull requests use the [upstream build script](scripts/install-public-snapshots.sh) to prepare snapshots.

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

The BOM check verifies both the Quarkus 3 default and the project’s selected Connector/J 26.10.0. The full build requires zero skipped tests. [CI](.github/workflows/ci.yml) also checks build logs, authentication-only packages, and individual messaging adapters. The ONS tests run against a local gRPC endpoint and a RocketMQ container. Verify managed service credentials and permissions in the target environment.

If your Maven settings already provide access to the snapshot repository, you can run the same checks directly.

```bash
export DDD4J_QUARKUS_CI_REPO="$(mktemp -d)"
./mvnw-quarkus -B -U -f .github/maven/ddd4j-remote-consumer/pom.xml \
  -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
  -Dmaven.resolver.transport=wagon dependency:go-offline
python3 -B ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py
./mvnw-quarkus -B -U -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" clean verify -DskipTests=false
python3 -B scripts/verify-test-reports.py --reject-skipped .
```

**Build notes**

- `master` and `feature/4.0.x` use Maven model `4.1.0`. The workspace reader used by Quarkus tests still expects `<modules>`. If you see `Unrecognised tag: subprojects`, check the aggregator POM and use `./mvnw-quarkus`.
- [Maven setup](.github/actions/configure-maven/action.yml) builds dependencies from pinned commits on master and for public pull requests. Both protected maintenance branches resolve published snapshots using read-only credentials from `MAVEN_SETTINGS_XML`. Keep credentials out of source control, issues, and build logs.
- The [log check](scripts/verify-quarkus-log.py) detects JaCoCo instrumentation failures and Netty DNS fallback on macOS. The R2DBC example includes native resolvers for both Intel and Apple Silicon.

For historical build records, see [P5-A](docs/superpowers/specs/2026-09-08-quarkus-production-extension-convergence-design.md#9-p5-a-本地完成证据2026-09-09) and [P5-B0](docs/P5-B0-LOCAL-VERIFICATION.md).

</details>

### License

DDD4J Quarkus is licensed under the [Apache License 2.0](LICENSE).
