<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus"><img src="docs/assets/branding/ddd4j-quarkus-logo-v1.png" width="112" alt="Ddd4j Quarkus"></a>
</p>

<h1 align="center">Ddd4j Quarkus</h1>

<p align="center">
  <strong>Domain-driven design and CQRS for Quarkus applications</strong>
</p>

<p align="center">
  <a href="pom.xml"><img src="https://img.shields.io/badge/Java-21-ED8B00" alt="Java 21"></a>
  <a href="ddd4j-quarkus-dependencies/pom.xml"><img src="https://img.shields.io/badge/Quarkus-3.40.2.1-4695EB" alt="Quarkus 3.40.2.1"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml?query=branch%3Amaster"><img src="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml/badge.svg?branch=master" alt="CI · master"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-2563EB" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <a href="README.md">简体中文</a> ·
  <a href="#quickstart">Quick start</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#samples">Examples</a> ·
  <a href="#integration">Integration</a> ·
  <a href="#configuration">Configuration</a> ·
  <a href="#modules">Modules</a> ·
  <a href="#docs">Docs</a> ·
  <a href="#contributing">Contributing</a>
</p>

**Ddd4j Quarkus** brings [Ddd4j](https://github.com/ddd-4-java/ddd4j) aggregates, repositories, commands, and events to Quarkus. Write business rules in Java, wire application services and repositories with CDI, and add Panache, separate read models, or a message broker as your application grows.

```text
POST /api/orders/{id}/pay
  └─ Quarkus REST → Application service → Order.pay()
                                         ├─ CREATED → PAID → HTTP 200
                                         └─ PAID / SHIPPED → HTTP 409
```

- **New to DDD?** [Run the order example](#quickstart) and see how a rule in the aggregate determines an HTTP response.
- **Building a commerce service?** [Follow a purchase](ddd4j-quarkus-samples/TRADE.md) through price snapshots, payment retries, transaction rollback, and the outbox.
- **Already using Quarkus?** [Import the BOM](#integration) and choose the persistence, authentication, and messaging modules you need.

<a id="quickstart"></a>

## Quick start

Use [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) to place an order, pay for it, ship it, and try to cancel it. The default repository keeps orders in memory. You can run the app without a separate database or message broker.

### 1. Get the source

Install JDK 21, Git, Bash, curl 7.71+, and Python 3. The repository includes the Maven Wrapper. The default branch `master` follows `feature/4.0.x`. For JDK 17, see [supported versions](#versions).

```bash
git clone --branch master https://github.com/ddd-4-java/ddd4j-quarkus.git
cd ddd4j-quarkus
```

### 2. Build the example

**No private repository credentials are required.** The commands below fetch pinned revisions of Easy4J and Ddd4j from GitHub, install the snapshots in a temporary Maven repository, and build and test the example. Maven and the Quarkus tests both use the [public repository settings](.github/maven/public-settings.xml). You need access to GitHub and Maven Central. The subshell keeps these settings local to this build.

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
<summary>Already have access to the Ddd4j snapshot repository? Use this command instead</summary>

```bash
./mvnw-quarkus -B -ntp -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
```

</details>

### 3. Run the application

Start the application from the repository root. Keep the entire `quarkus-app` directory together.

```bash
java -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

In a second terminal, create an order and capture its ID from the response. Each subsequent request uses that same order.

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

Watch `data.status` change from `CREATED` to `PAID` and then to `SHIPPED`. The final request should return **HTTP 409 Conflict** with the message `shipped order cannot be cancelled`. The order aggregate enforces this rule.

<details>
<summary>Replay the requests with Panache and H2</summary>

Press `Ctrl+C` to stop the app. Start the same build with the Panache profile.

```bash
java -Dquarkus.profile=panache -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar
```

The [profile configuration](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/resources/application.properties) enables Hibernate ORM and an in-memory H2 database. Both modes discard orders when the process exits. Use a different `orderNo` for each new order in the same H2 session.

</details>

<a id="architecture"></a>

## Order processing architecture

Follow `POST /api/orders/{id}/pay` through the application. The HTTP resource receives the order ID. The application service loads the order through a repository, and the aggregate decides whether it can accept payment. The same rule applies to both repository implementations.

```mermaid
flowchart LR
    HTTP["OrderResource"] --> App["OrderApplicationService"]
    App -->|pay| Order["Order"]
    Order -->|register| Event["OrderPaidEvent"]
    App -->|find / save| Port["OrderRepository"]
    Port -.-> Memory["InMemoryOrderRepository"]
    Port -.-> DB["Panache + H2"]
```

[Order.pay()](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) accepts payment only for a newly created order. Once the check passes, the aggregate changes its state and records a domain event.

```java
public void pay() {
    assertStatus(OrderStatus.CREATED, "only created order can be paid");
    this.status = OrderStatus.PAID;
    registerEvent(new OrderPaidEvent(id, orderNo));
}
```

| Where to look | What to trace |
| --- | --- |
| [OrderResource](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) → [OrderApplicationService](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) | How the request reaches `payOrder` and how the saved order becomes a DTO |
| [OrderRepository](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) → [LayeredSampleConfig](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) | How CDI selects the in-memory or database implementation of the same interface |
| [OrderRepositoryImpl](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) → [LayeredOrderApplicationTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java) | How Panache persists orders and how the test exercises the order lifecycle |

**When does the event reach a listener?** The Panache repository publishes in-process events after the transaction commits. If the process exits between commit and publication, the callback can be lost. For durable storage of pending events, see the [outbox in the commerce example](ddd4j-quarkus-samples/TRADE.md).

<a id="samples"></a>

## Example applications

The [examples](ddd4j-quarkus-samples/README.md) include 13 runnable applications and 13 shared modules. Start with the layered example to explore aggregates and repositories. The commerce apps let you compare implementations of the same business workflow.

| Topic | Application | Default port | Try it |
| --- | --- | --- | --- |
| Layered architecture | [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | 8080 | Switch between an in-memory repository and Panache with H2 |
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

<a id="integration"></a>

## Add Ddd4j to a Quarkus project

<a id="versions"></a>

### Supported versions

| Branch | JDK | Maven Wrapper | Quarkus | Ddd4j |
| --- | --- | --- | --- | --- |
| [feature/4.0.x](https://github.com/ddd-4-java/ddd4j-quarkus/tree/feature/4.0.x) | 21 | `./mvnw-quarkus` · 4.0.0-rc-6 | 3.40.2.1 | 3.0.x |
| [feature/3.3.x](https://github.com/ddd-4-java/ddd4j-quarkus/tree/feature/3.3.x) | 17 / 21 | `./mvnw` · 3.9.16 | 3.40.2.1 | 2.0.x |

Branch names track Ddd4j Quarkus releases. Both branches use Quarkus 3. See the [BOM](ddd4j-quarkus-bom/pom.xml) for the exact snapshot version on this branch.

### Manage versions with the BOM

Keep your existing parent POM and Quarkus platform BOM. Merge the following entries into the corresponding sections of your `pom.xml`. Your application needs a Maven repository that can resolve `4.0.x.20260630-SNAPSHOT`. The quick start uses a separate temporary repository.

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

This example adds DDD and Panache. Omit `ddd4j-quarkus-data-panache` if you use another persistence provider. New projects can also inherit [ddd4j-quarkus-parent](ddd4j-quarkus-parent/pom.xml) to reuse the build plugin configuration.

<details>
<summary>Use the Ddd4j Quarkus parent POM</summary>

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

## Configure your application

Configure the modules you use in `src/main/resources/application.properties`. This example runs the app on port 8081 and selects the local cache provider for `ddd4j-quarkus-cache`.

```properties
quarkus.http.port=8081
ddd4j.cache.default-type=CAFFEINE
```

- **Cache** · The [cache configuration](ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheConfig.java) defaults to `CAFFEINE` and also accepts `GUAVA` and `HUTOOL`. The [build step](ddd4j-quarkus-cache/src/main/java/io/ddd4j/quarkus/cache/Ddd4jCacheBuildItemProducer.java) validates this setting. Rebuild after changing it.
- **Native JWT** · The [default verifier](ddd4j-quarkus-auth/ddd4j-quarkus-auth-jwt/src/main/java/io/ddd4j/quarkus/auth/jwt/Ddd4jJwtQuarkusConfig.java) reads `ddd4j.jwt.public-key` (a Base64-encoded X.509 RSA public key), `ddd4j.jwt.issuer`, and `ddd4j.jwt.audience`. Supply your own `JwtVerifier` to check revocation. The example’s [DemoTokens](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/src/main/java/io/ddd4j/quarkus/sample/jwt/DemoTokens.java) stores revoked token IDs in memory.

<a id="modules"></a>

## Module guide

[Ddd4j](https://github.com/ddd-4-java/ddd4j) provides the shared CDI, CQRS, and event store bindings in `io.ddd4j:ddd4j-runtime-quarkus`. This repository contains the Quarkus integration modules and examples. For Spring Boot applications, see [Ddd4j Boot](https://github.com/ddd-4-java/ddd4j-boot).

| Module | Purpose |
| --- | --- |
| [dependencies](ddd4j-quarkus-dependencies) · [bom](ddd4j-quarkus-bom) · [parent](ddd4j-quarkus-parent) | Platform dependencies, module versions for consumers, and build plugins |
| [ddd](ddd4j-quarkus-ddd) · [web](ddd4j-quarkus-web) | DDD, CQRS, event store integration, and web health checks |
| [data](ddd4j-quarkus-data) · [cache](ddd4j-quarkus-cache) | JPA, Panache, event storage, data access policies, encryption, auditing, and cache configuration |
| [auth](ddd4j-quarkus-auth) | Choose one adapter per application from Sa-Token, Shiro, and native JWT |
| [mq](ddd4j-quarkus-mq) | Messaging APIs, broker adapters, and integration test fixtures |
| [extensions](ddd4j-quarkus-extensions) | Validation, Jackson, Excel, license checks, Testcontainers, and other extensions |

The [RocketMQ module](ddd4j-quarkus-mq/ddd4j-quarkus-mq-rocketmq) bundles its isolated logging implementation. Add the [Testcontainers extension](ddd4j-quarkus-extensions/ddd4j-quarkus-extension-testcontainers) with `test` scope for Docker Java and HttpClient 5 compatibility. The [MQ test module](ddd4j-quarkus-mq/ddd4j-quarkus-mq-testcontainers) manages broker containers.

<a id="docs"></a>

## Documentation

[Example guides](ddd4j-quarkus-samples/README.md) · [Authentication migration](docs/MIGRATION-auth-security-to-satoken.md) · [Maven 4 and Quarkus](docs/MAVEN4-QUARKUS-SETTINGS-WORKAROUND.md) · [Dependency maintenance](docs/DEPENDENCY-MAINTENANCE.md) · [Security checks](docs/superpowers/specs/2026-12-17-security-gate.md)

On `master`, the [Security gate](.github/workflows/security.yml) runs on a schedule or by manual dispatch. It checks the commit, scan result, and report digest for each maintenance branch.

<a id="contributing"></a>
<a id="p5-a-发布依赖与本地构建"></a>

## How to contribute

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

**Build notes**

- `feature/4.0.x` uses Maven model `4.1.0`. The workspace reader used by Quarkus tests still expects `<modules>`. If you see `Unrecognised tag: subprojects`, check the aggregator POM and use `./mvnw-quarkus`.
- [Maven setup](.github/actions/configure-maven/action.yml) builds dependencies from pinned commits on master and for public pull requests. Both protected maintenance branches resolve published snapshots using read-only credentials from `MAVEN_SETTINGS_XML`. Keep credentials out of source control, issues, and build logs.
- The [log check](scripts/verify-quarkus-log.py) detects JaCoCo instrumentation failures and Netty DNS fallback on macOS. The R2DBC example includes native resolvers for both Intel and Apple Silicon.

For historical build records, see [P5-A](docs/superpowers/specs/2026-09-08-quarkus-production-extension-convergence-design.md#9-p5-a-本地完成证据2026-09-09) and [P5-B0](docs/P5-B0-LOCAL-VERIFICATION.md).

</details>

## License

Ddd4j Quarkus is licensed under the [Apache License 2.0](LICENSE).
