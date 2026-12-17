# Migration Guide: `ddd4j-quarkus-auth-security` → `ddd4j-quarkus-auth-satoken`

**Status**: `ddd4j-quarkus-auth-security` is deprecated since **4.1.0** and scheduled for removal in **5.0.0**.

## Why deprecate?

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

## Migration Steps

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

**New** (sa-token based):

```java
@ApplicationScoped
public class MySecurityConfig {
    @Inject SubjectProvider provider;  // from ddd4j-quarkus-auth-satoken

    public Subject currentSubject() {
        return provider.getSubject();
    }
}
```

> Note: both providers implement the same `io.ddd4j.core.subject.SubjectProvider`
> interface and are registered into `io.ddd4j.core.util.SubjectKit` at startup —
> business code that depends only on `SubjectKit` / `SubjectProvider` needs no change.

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

## Reference

- sa-token documentation: https://sa-token.dev33.cn/
- ddd4j-quarkus-auth-satoken sample: `ddd4j-quarkus-samples/ddd4j-quarkus-sample-satoken/` (use `-Pauth-lite` for the standalone session demo)
- Issue tracker: https://github.com/ddd-4-java/ddd4j-quarkus/issues

## Support

If you cannot migrate immediately:

- The `ddd4j-quarkus-auth-security` module remains available in 4.x.y versions
- Binary compatibility is preserved (no API breakage in 4.x)
- Removal targeted for 5.0.0 (estimated 2026-Q4)
