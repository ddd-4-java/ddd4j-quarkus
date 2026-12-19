<p align="center">
  <a href="https://github.com/ddd-4-java/ddd4j-quarkus"><img src="docs/assets/branding/ddd4j-quarkus-logo-v1.png" width="112" alt="Ddd4j Quarkus"></a>
</p>

<h1 align="center">Ddd4j Quarkus</h1>

<p align="center">
  <strong>Domain-driven design and CQRS for Quarkus applications</strong>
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
POST /orders/{id}/pay
  └─ Quarkus REST → JWT → OrderResource
                          ├─ Buyer            → PAID → HTTP 200
                          ├─ Another buyer   → HTTP 403
                          └─ Another tenant  → HTTP 404
```

- **Adding authentication?** [Run the JWT order example](#quickstart) and check access across users, roles, and tenants.
- **New to DDD?** [Trace a payment](#architecture) through the application service, aggregate, and repository.
- **Already using Quarkus?** [Import the BOM](#integration) and choose the persistence, authentication, and messaging modules you need.

<a id="quickstart"></a>

## Quick start

Start a Quarkus HTTP service with the [JWT example](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md). A buyer creates and pays for an order, then a shipping operator ships it. The example uses temporary keys and in-memory orders, so it needs no database or external identity provider.

### 1. Get the source

Install JDK 17, Git, Bash, curl 7.71+, and Python 3. The wrapper provides Maven 3.9.16. Use JDK 17 to compile the public upstream snapshots. The project itself is tested on JDK 17 and 21. See [supported versions](#versions).

```bash
git clone --branch feature/3.3.x https://github.com/ddd-4-java/ddd4j-quarkus.git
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
  ./mvnw -B -ntp -Dmaven.repo.local="$DDD4J_QUARKUS_CI_REPO" \
    -Dmaven.settings="$PWD/.github/maven/public-settings.xml" \
    -pl :ddd4j-quarkus-sample-jwt -am clean verify -DskipTests=false
)
```

<details>
<summary>Already have access to the Ddd4j snapshot repository? Use this command instead</summary>

```bash
./mvnw -B -ntp -pl :ddd4j-quarkus-sample-jwt -am clean verify -DskipTests=false
```

</details>

### 3. Run the application

Run the packaged example from the repository root. The script creates temporary passwords and starts two processes in turn, first for authentication and then for order processing. It sends HTTP requests on ephemeral ports and shuts down each service when finished.

```bash
python3 -B scripts/verify-jwt-runner.py
```

Look for both results in the output.

```text
JWT packaged runner passed, trade = False
JWT packaged runner passed, trade = True
```

The [verification script](scripts/verify-jwt-runner.py) expects `401` for anonymous access, `403` when another buyer tries to pay, and `404` when a different tenant tries to access the order. The buyer receives `PAID` and the shipping operator receives `SHIPPED`.

For manual requests, follow the [JWT guide](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) to set temporary passwords and start `quarkus-run.jar`. Set `DEMO_TRADE=false` for authentication alone. Keep passwords and tokens out of logs.

<a id="architecture"></a>

## Order processing architecture

The layered example is separate from the JWT app. It starts the HTTP resources with `@QuarkusTest` and sends a request to `POST /api/orders/{id}/pay`. The application service loads the order through the repository, and the aggregate decides whether it can accept payment.

```mermaid
flowchart LR
    HTTP["OrderResource"] --> App["OrderApplicationService"]
    App -->|pay| Order["Order"]
    Order -->|register| Event["OrderPaidEvent"]
    App -->|find / save| Port["OrderRepository"]
    Port -.-> Memory["InMemoryOrderRepository"]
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
| [OrderResource](ddd4j-quarkus-samples/ddd4j-quarkus-sample-adapter/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) → [OrderApplicationService](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) | How the request reaches `payOrder` and how the saved order becomes a DTO |
| [OrderRepository](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/repository/OrderRepository.java) → [LayeredSampleConfig](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) | How CDI supplies the in-memory repository to the application service |
| [OrderRepositoryImpl](ddd4j-quarkus-samples/ddd4j-quarkus-sample-infrastructure/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) → [LayeredOrderApplicationTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/test/java/io/ddd4j/quarkus/sample/layered/LayeredOrderApplicationTest.java) | Compare the infrastructure adapter with the in-memory implementation used in the test |

With snapshot access, run the command below from the repository root. For a public build, replace `:ddd4j-quarkus-sample-jwt` in the quick start with `:ddd4j-quarkus-sample-layered`. The test checks `CREATED`, `PAID`, and `SHIPPED` in sequence.

```bash
./mvnw -B -ntp -pl :ddd4j-quarkus-sample-layered -am clean verify -DskipTests=false
```

<a id="samples"></a>

## Example applications

The [examples](ddd4j-quarkus-samples/README.md) contain 14 modules. JWT and the session examples produce runnable packages. Start with the integration tests for layered orders and messaging.

| Topic | Modules | Try it |
| --- | --- | --- |
| Identity and orders | [jwt](ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md) | Run the packaged app to check identity, revocation, roles, and tenant isolation |
| Sessions | [auth-satoken](ddd4j-quarkus-samples/ddd4j-quarkus-sample-auth-satoken) · [auth-shiro](ddd4j-quarkus-samples/ddd4j-quarkus-sample-auth-shiro) | Compare the satoken and X-Session-Id headers and retry after signing out |
| Layered orders | [layered](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered) | Follow order creation, payment, and shipping in the Quarkus integration test |
| Messaging | [mq-disruptor](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-disruptor/README.md) · [mq-kafka](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-kafka/README.md) · [mq-rabbitmq](ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-rabbitmq/README.md) | Compare in-process events with delivery through a broker |
| Domain and use cases | [domain](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain) · [app](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app) · [client](ddd4j-quarkus-samples/ddd4j-quarkus-sample-client) | Order aggregates, application services, commands, and DTOs |
| Adapters and contracts | [adapter](ddd4j-quarkus-samples/ddd4j-quarkus-sample-adapter) · [infrastructure](ddd4j-quarkus-samples/ddd4j-quarkus-sample-infrastructure) · [common](ddd4j-quarkus-samples/ddd4j-quarkus-sample-common) · [api](ddd4j-quarkus-samples/ddd4j-quarkus-sample-api) | HTTP resources, repository implementations, and shared contracts |

The Sa-Token and Shiro examples establish sessions using demo user IDs. In your application, validate credentials first and load roles and permissions from your authorization service.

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

Keep your existing parent POM and Quarkus platform BOM. Merge the following entries into the corresponding sections of your `pom.xml`. Your application needs a Maven repository that can resolve `3.3.x.20260630-SNAPSHOT`. The quick start uses a separate temporary repository.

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

This example adds DDD and Panache. Omit `ddd4j-quarkus-data-panache` if you use another persistence provider. New projects can also inherit [ddd4j-quarkus-parent](ddd4j-quarkus-parent/pom.xml) to reuse the build plugin configuration.

<details>
<summary>Use the Ddd4j Quarkus parent POM</summary>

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

[Example guides](ddd4j-quarkus-samples/README.md) · [Authentication migration](docs/MIGRATION-auth-security-to-satoken.md) · [Dependency maintenance](docs/weekly-dependencies.md) · [Security checks](docs/superpowers/specs/2026-12-17-security-gate.md)

<a id="contributing"></a>

## How to contribute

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

## License

Ddd4j Quarkus is licensed under the [Apache License 2.0](https://github.com/ddd-4-java/ddd4j-quarkus/blob/master/LICENSE).
