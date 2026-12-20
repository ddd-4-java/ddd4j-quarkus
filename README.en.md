<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus"><img src="docs/assets/branding/ddd4j-quarkus-logo-v1.png" width="104" alt="DDD4J Quarkus"></a>
</p>

<h1 align="center">DDD4J Quarkus</h1>

<p align="center">
  <strong>DDD4J repositories, command dispatch and domain events for Quarkus</strong>
</p>

<p align="center">
  <a href="pom.xml"><img src="https://img.shields.io/badge/Java-17-ED8B00" alt="Java 17"></a>
  <a href="ddd4j-quarkus-dependencies/pom.xml"><img src="https://img.shields.io/badge/Quarkus-3.40.2.1-4695EB" alt="Quarkus 3.40.2.1"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml?query=branch%3Afeature%2F3.3.x"><img src="https://github.com/ddd-4-java/ddd4j-quarkus/actions/workflows/ci.yml/badge.svg?branch=feature%2F3.3.x" alt="CI · feature/3.3.x"></a>
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus/blob/master/LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-2563EB" alt="Apache License 2.0"></a>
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

**DDD4J Quarkus** brings [DDD4J](https://github.com/ddd-4-java/ddd4j) domain models to Quarkus. In the order example, the aggregate decides when an order can be paid for or cancelled. The application service loads and saves orders through a repository. The layered example uses CDI to inject an in-memory repository so you can test the rules in isolation.

<p align="center">
  <img src="assets/ddd4j-quarkus-layers.svg" width="100%" alt="The Quarkus application defines use cases and transaction boundaries. DDD4J Quarkus wires adapters through CDI. DDD4J supplies aggregates, repository interfaces, commands and domain events.">
</p>

**Current branch** · `feature/3.3.x` · Quarkus 3.40.2.1 · JDK 17 / 21 · DDD4J 2.0.x · [Other versions](#versions)

Already using Quarkus? [Add the dependencies](#integration). To see who can pay for and ship an order, explore the [order example](#samples).

<a id="quickstart"></a>

## Quick start · Process an order in Quarkus

Start a Quarkus HTTP service with the [JWT example](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md). A buyer creates and pays for an order, then a shipping operator ships it. The example uses temporary keys and in-memory orders, so it needs no database or external identity provider.

### 1. Build the example

Install JDK 17, Git, Bash, curl 7.71+, and Python 3. The wrapper provides Maven 3.9.16. Use JDK 17 to compile the public upstream snapshots. The project itself is tested on JDK 17 and 21. See [supported versions](#versions).

```bash
git clone --branch feature/3.3.x https://github.com/ddd-4-java/ddd4j-quarkus.git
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
  ./mvnw -B -ntp -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    -Dmaven.settings="$PWD/.github/maven/public-settings.xml" \
    -pl :ddd4j-quarkus-sample-jwt -am clean verify -DskipTests=false
)
```

</details>

<details>
<summary>Build with your configured DDD4J snapshot repository</summary>

```bash
./mvnw -B -ntp -pl :ddd4j-quarkus-sample-jwt -am clean verify -DskipTests=false
```

</details>

### 2. Run the JWT order example

Run the packaged example from the repository root. The script creates temporary passwords and starts two processes in turn, first for authentication and then for order processing. It sends HTTP requests on ephemeral ports and shuts down each service when finished.

```bash
python3 -B scripts/verify-jwt-runner.py
```

Look for both results in the output.

```text
JWT packaged runner passed, trade = False
JWT packaged runner passed, trade = True
```

### 3. Check access permissions

The [verification script](scripts/verify-jwt-runner.py) expects `401` for anonymous access, `403` when another buyer tries to pay, and `404` when a different tenant tries to access the order. The buyer receives `PAID` and the shipping operator receives `SHIPPED`.

For manual requests, follow the [JWT guide](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) to set temporary passwords and start `quarkus-run.jar`. Set `DEMO_TRADE=false` for authentication alone. Keep passwords and tokens out of logs.

<a id="integration"></a>

## Add DDD4J to an existing Quarkus application

Keep your parent POM and Quarkus platform BOM. Import the [DDD4J Quarkus BOM](ddd4j-quarkus-bom/pom.xml) into your `pom.xml` and select the modules you need. This example adds DDD and Panache.

Your Maven repository must provide `3.3.x.20260630-SNAPSHOT` for this branch. The quick start runs `verify` to build and test the example and its dependencies. It does not install the modules in your local Maven repository.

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

`ddd4j-quarkus-ddd` integrates DDD, CQRS and event storage. Omit `ddd4j-quarkus-data-panache` if you use another persistence provider. For native JWT integration on this branch, see the [JWT example POM](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/pom.xml).

<details>
<summary>Use the DDD4J Quarkus parent POM for a new application</summary>

[ddd4j-quarkus-parent](ddd4j-quarkus-parent/pom.xml) manages both BOMs and the build plugins. Declare the modules you need under `<dependencies>`.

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

## Order examples · Roles, order ownership and tenant isolation

Can a second buyer in the same tenant pay for someone else’s order? What can a user from a different tenant learn from the order ID? The [verification script](scripts/verify-jwt-runner.py) in the [quick start](#quickstart) exercises these cases with four accounts.

| Action | Expected result |
| --- | --- |
| Call `GET /me` without a token | HTTP 401 |
| Pay as another buyer in the same tenant | HTTP 403 |
| Pay from another tenant | HTTP 404, keeping the existence of the order private |
| Try to ship as the buyer | HTTP 403 |
| Pay as the order owner, then ship as the shipping agent | The order moves to `PAID` and then `SHIPPED` |
| Call `GET /me` with the original token after logout | HTTP 401 |

### Choose an example

The [examples](ddd4j-quarkus-samples/README.md) contain 14 modules. JWT and the session examples produce runnable packages. Start with the integration tests for layered orders and messaging.

| Topic | Modules | Try it |
| --- | --- | --- |
| Identity and orders | [jwt](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) | Run the packaged app to check identity, revocation, roles, and tenant isolation |
| Sessions | [auth-satoken](ddd4j-quarkus-samples/ddd4j-quarkus-sample-auth-satoken) · [auth-shiro](ddd4j-quarkus-samples/ddd4j-quarkus-sample-auth-shiro) | Compare the satoken and X-Session-Id headers and retry after signing out |
| Layered orders | [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | Follow order creation, payment, and shipping in the [Quarkus integration test](#architecture) |
| Messaging | [mq-disruptor](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-disruptor/README.md) · [mq-kafka](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-kafka/README.md) · [mq-rabbitmq](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-rabbitmq/README.md) | Compare in-process events with delivery through a broker |
| Domain and use cases | [domain](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain) · [app](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app) · [client](ddd4j-quarkus-samples/ddd4j-quarkus-sample-client) | Order aggregates, application services, commands, and DTOs |
| Adapters and contracts | [adapter](ddd4j-quarkus-samples/ddd4j-quarkus-sample-adapter) · [infrastructure](ddd4j-quarkus-samples/ddd4j-quarkus-sample-infrastructure) · [common](ddd4j-quarkus-samples/ddd4j-quarkus-sample-common) · [api](ddd4j-quarkus-samples/ddd4j-quarkus-sample-api) | HTTP resources, repository implementations, and shared contracts |

The Sa-Token and Shiro examples establish sessions using demo user IDs. In your application, validate credentials first and load roles and permissions from your authorization service.

<a id="architecture"></a>

## How Quarkus wires the order repository

The layered example runs separately from the JWT application. [LayeredOrderApplicationTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java) starts [OrderResource](ddd4j-quarkus-samples/ddd4j-quarkus-sample-adapter/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) with `@QuarkusTest` and calls `POST /api/orders/{id}/pay`. [OrderApplicationService](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) loads the order, calls the aggregate, saves the result and returns a DTO.

```java
public OrderDTO payOrder(Long orderId) {
    Order order = findRequired(orderId);
    order.pay();
    return orderMapper.toDTO(orderRepository.save(order));
}
```

[Order.pay()](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) accepts payment only for a newly created order. Once the check passes, the aggregate changes its state and records a domain event.

```java
public void pay() {
    assertStatus(OrderStatus.CREATED, "only created order can be paid");
    this.status = OrderStatus.PAID;
    registerEvent(new OrderPaidEvent(id, orderNo));
}
```

The service depends on the [OrderRepository](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) interface. A CDI producer in [LayeredSampleConfig](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) supplies the in-memory repository for the layered tests. Compare it with [OrderRepositoryImpl](ddd4j-quarkus-samples/ddd4j-quarkus-sample-infrastructure/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) in the infrastructure module to explore persistence.

```java
@Produces
@Singleton
public OrderRepository orderRepository() {
    return new InMemoryOrderRepository();
}
```

With snapshot access, run the command below from the repository root. For a public build, replace `:ddd4j-quarkus-sample-jwt` in the quick start with `:ddd4j-quarkus-sample-layered`. The test checks `CREATED`, `PAID`, and `SHIPPED` in sequence.

```bash
./mvnw -B -ntp -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
```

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

- **Explore the examples** · [Example guides](ddd4j-quarkus-samples/README.md) · [Authentication migration](docs/MIGRATION-auth-security-to-satoken.md)
- **Build and maintain** · [Dependency maintenance](docs/weekly-dependencies.md) · [Security checks](docs/superpowers/specs/2026-12-17-security-gate.md)

<a id="contributing"></a>

### How to contribute

Open an [issue](https://github.com/ddd-4-java/ddd4j-quarkus/issues) to report a reproducible bug or discuss a design. Before opening a pull request, read the [contributing guide](CONTRIBUTING.md), add tests for your change, and include the branch, JDK, and commands needed to reproduce the behavior.

<a id="33x-消息往返与零跳过验收"></a>

<details>
<summary>Run the full build with an empty Maven repository</summary>

These commands require Docker and access to the snapshot repository. Public pull requests use the [upstream build script](scripts/install-public-snapshots.sh) to prepare snapshots.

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

The full build requires zero skipped tests. [CI](.github/workflows/ci.yml) verifies JDK 17 and 21. Mica MQTT exercises both client configurations against Mosquitto. ONS uses the real SDK, a local TLS/gRPC endpoint, and a RocketMQ container to verify delivery and acknowledgement. Verify managed service credentials and permissions separately in the target environment.

**Build notes**

- `feature/3.3.x` uses JDK 17, Maven 3.9.16, and POM model `4.0.0`. Run `./mvnw` from the repository root.
- [Maven setup](.github/actions/configure-maven/action.yml) builds dependencies from pinned commits for public pull requests. Protected builds resolve published snapshots using read-only credentials from `MAVEN_SETTINGS_XML`. Keep credentials out of source control, issues, and build logs.
- Use the [log checker](scripts/verify-quarkus-log.py) to detect Quarkus configuration warnings.

For historical build records, see [P5-A](docs/CAPABILITY-ALIGNMENT.md) and [P5-B0](docs/P5-B0-LOCAL-VERIFICATION.md).

</details>

### License

DDD4J Quarkus is licensed under the [Apache License 2.0](https://github.com/ddd-4-java/ddd4j-quarkus/blob/master/LICENSE).
