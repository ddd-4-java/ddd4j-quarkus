# Migration Guide: `ddd4j-quarkus-auth-security` → `ddd4j-quarkus-auth-satoken`

This maintenance line has removed the Spring Security adapter and its BOM entry. Migrate before upgrading.

## What changed?

Spring Security requires the Spring ecosystem (Spring IoC, Spring AOP, etc.). In a Quarkus environment, this creates
unnecessary baggage:

- Quarkus uses Arc CDI (not Spring IoC)
- Quarkus uses RESTEasy Reactive (not Spring MVC)
- Spring Security in Quarkus requires `quarkus-spring-security` extension or manual adaptation

`ddd4j-quarkus-auth-satoken` provides:

- Native Quarkus integration (CDI, JTA, JAX-RS)
- No Spring runtime dependencies
- Ddd4j `R` errors with HTTP 401 for missing or invalid sessions and HTTP 403 for insufficient roles or permissions
- Annotation-based permission control (`@SaCheckPermission`, `@SaCheckRole`)
- Distributed session support
- Multi-tenant token isolation

## Migration steps

### 1. Update `pom.xml`

**Remove**:

```xml
<dependency>
    <groupId>io.ddd4j.quarkus</groupId>
    <artifactId>ddd4j-quarkus-auth-security</artifactId>
    <version>${ddd4j-quarkus.version}</version>
</dependency>
```

**Add**:

```xml
<dependency>
    <groupId>io.ddd4j.quarkus</groupId>
    <artifactId>ddd4j-quarkus-auth-satoken</artifactId>
    <version>${ddd4j-quarkus.version}</version>
</dependency>
```

### 2. Update Java code

**Old** (Spring Security based):

```java
@ApplicationScoped
public class MySecurityConfig {
    @Inject SecuritySubjectProvider provider;  // deprecated

    public Subject currentSubject() {
        return provider.getCurrentSubject();
    }
}
```

**New** (Sa-Token):

```java
@ApplicationScoped
public class MySecurityConfig {
    @Inject SubjectProvider provider;

    public Subject currentSubject() {
        return provider.getSubject();
    }
}
```

Use `io.ddd4j.core.subject.SubjectProvider` and `io.ddd4j.core.subject.Subject`.
The [Sa-Token adapter](../ddd4j-quarkus-auth/ddd4j-quarkus-auth-satoken/src/main/java/io/ddd4j/quarkus/auth/satoken/Ddd4jSaTokenQuarkusConfig.java)
registers the provider with `io.ddd4j.core.util.SubjectKit` when the application starts.

### 3. Configuration

**Old** `application.properties`:

```properties
# Spring Security config (removed)
spring.security.user.name=admin
spring.security.user.password=xxx
```

**New** `application.properties`:

```properties
ddd4j.auth.satoken.enabled=true
ddd4j.auth.satoken.annotation-interceptor-enabled=true
ddd4j.auth.satoken.token-namespace=my-service
ddd4j.auth.satoken.login-type=user
ddd4j.auth.satoken.token-ttl-seconds=7200
ddd4j.auth.satoken.active-timeout-seconds=-1
ddd4j.auth.satoken.authentication-mode=session
```

The example reads tokens from the `my-service-token` header by default. Supply a CDI
`SaTokenConfig` for native options such as token prefix, cookie reading, or token style.
Provide a `SubjectDataProvider` CDI bean so Sa-Token permission checks can read the logged-in
principal's application roles and permissions. An explicit `StpInterface` bean takes precedence.

For distributed sessions, provide a Redis-backed `SaTokenDao` and its serializer as CDI beans.
Use worker-thread REST endpoints, such as a resource annotated with `@Blocking`, when the DAO
performs synchronous I/O.

### 4. Permission annotations

**Old** (Spring Security):

```java
@PreAuthorize("hasRole('ADMIN')")
public void deleteUser(Long id) { ... }
```

**New** (sa-token):

```java
@SaCheckRole("ADMIN")
public void deleteUser(Long id) { ... }
```

## Run the sample

From the repository root, use JDK 17 and the Maven 3 wrapper. Follow the [build instructions](../README.md#contributing) to resolve the DDD4J 2.0.x snapshots.

```bash
./mvnw -B -U -Pauth-lite -Dddd4j.auth.lite=true -pl :ddd4j-quarkus-sample-satoken -am clean verify -DskipTests=false
./ddd4j-quarkus-samples/scripts/run-auth.sh satoken lite
```

The [Sa-Token sample](../ddd4j-quarkus-samples/ddd4j-quarkus-sample-satoken) also runs a full trade application. See [both authentication modes](../ddd4j-quarkus-samples/README.md#认证应用的两种构建方式) for sample-specific headers, ports and test requests.

## Reference

- sa-token documentation: https://sa-token.dev33.cn/
- Issue tracker: https://github.com/ddd-4-java/ddd4j-quarkus/issues

## Other choices

Use a single provider. Existing Shiro applications can select ddd4j-quarkus-auth-shiro. For stateless services see the [native JWT example](../ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/README.md).
