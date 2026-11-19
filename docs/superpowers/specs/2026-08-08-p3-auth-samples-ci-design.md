# P3 — Auth / Samples / CI/CD 设计

- 日期: 2026-08-08
- 作者: ddd-4-java
- 状态: 设计已确认 / 原始基线已对齐；历史 deferred backlog 已校正
- 范围: ddd4j-quarkus-{auth,samples} + .github/workflows/ci.yml + CONTRIBUTING.md
- 涉及模块: 5 个 auth 子模块 + 14 个 sample 子模块 + CI 工作流

## 1. 背景与问题

### 1.1 Auth 模块与样例的覆盖层级不一致

5 个 auth 子模块（jwt/satoken/shiro/security/license）中 JWT 和 License
已有直接 runtime fixture；Sa-Token、Shiro、Security 仍主要是
Producer/ConfigMapping，待由各自真实 runtime 集成补齐行为覆盖。

### 1.2 Samples 骨架未完整化

14 个 sample 子模块中，`layered`、`adapter`、`app`、`domain`、`client`、`common`、`infrastructure` 7 个为骨架（pom + 占位类），需要补齐
domain/app/infrastructure/adapter 四层实现。

### 1.3 CI 工作流缺失

原仓库无 `.github/workflows/ci.yml`，无 lint、无 JDK 矩阵、无 testcontainers integration job。

## 2. 目标

1. **auth-* 模块 Producer 化**：每个模块至少 1 个 Producer + 1 个 ConfigMapping
2. **samples 分层完整化**：domain 实体 + app service + infrastructure repository + adapter resource
3. **CI 工作流**：lint + JDK 21 build + testcontainers integration job
4. **CONTRIBUTING.md**：仓库结构 / 构建测试 / 提交规范 / CI 说明

## 3. 总体架构

### 3.1 Auth 模块结构

```
ddd4j-quarkus/ddd4j-quarkus-auth/
├── ddd4j-quarkus-auth-jwt/              # ✅ 完整（JwtSubject + Provider + jwt-config + JwtSubjectProviderQuarkusTest + JwtSubjectTest）
│   ├── JwtConfig / Ddd4jJwtQuarkusConfig / JwtSubjectProvider / JwtSubject / JwtFilter
│   └── 12 测试方法
├── ddd4j-quarkus-auth-satoken/          # 🟡 Producer only（Ddd4jSaTokenQuarkusConfig）
├── ddd4j-quarkus-auth-shiro/            # 🟡 Producer only（Ddd4jShiroQuarkusConfig）
├── ddd4j-quarkus-auth-security/         # 🟡 Producer only（Ddd4jSecurityQuarkusConfig，producer logic inlined）
└── ddd4j-quarkus-auth-license/          # 🟡 Producer（Ddd4jLicenseQuarkusConfig）+ 直接 runtime fixture + 显式声明 truelicense-core
```

**注**：旧 plan 提议的 `ddd4j-quarkus-auth-testcontainers` 共享 fixture
已取消，不计为完成项：`ddd4j-boot` 与两条 Quarkus 维护分支都没有该模块，
且 Sa-Token、Shiro、Security、License 没有共同的容器依赖。License/JWT
保留各自的直接 runtime fixture；其余 auth 行为由各模块/样例的真实
Quarkus runtime 集成验证，不再为了容器数量新增空壳模块。

### 3.2 Samples 分层

按 ddd4j-boot 风格实现分层：

```
ddd4j-quarkus-sample-layered/                       # ✅ 完整
└── LayeredOrderApplicationTest (QuarkusTest)
ddd4j-quarkus-sample-app/                          # 🟡 部分
└── Order 相关 command/dto/mapper/query/service (5 文件 + 8 测试)
ddd4j-quarkus-sample-domain/                       # ✅ 完整（9 实体 + 12 测试）
ddd4j-quarkus-sample-infrastructure/               # ✅ 完整（4 类 + 5 测试）
ddd4j-quarkus-sample-adapter/                      # ✅ 完整（2 类 + 5 测试）
ddd4j-quarkus-sample-client/                       # ✅ 完整（3 类 + 5 测试）
ddd4j-quarkus-sample-common/                       # ✅ 完整（5 类 + 8 测试）
ddd4j-quarkus-sample-auth-*（3 个）                # 🟡 AuthResource only；当前无 src/test
ddd4j-quarkus-sample-mq-*（3 个）                  # 🟡 Resource + application service + listener；SampleMq*BootTest 仅验证启动/Bean 注入，尚无发布→真实消费→投影 E2E
ddd4j-quarkus-sample-api/                          # 🟡 占位（1 类）
```

### 3.3 CI 工作流

```
.github/workflows/ci.yml
├── workflow-lint (ubuntu-latest, Maven 3.9 + actions/checkout)
│   └── mvn -B validate + verify -DskipTests
├── build (ubuntu-latest, JDK 21)
│   └── mvn -B verify (default test profile)
└── infrastructure-integration (ubuntu-latest, JDK 21)
    ├── docker-info 打印 docker 版本
    ├── docker rm -f quarkus-dev-services-*
    ├── mvn -B verify -Pintegration -pl ddd4j-quarkus-mq/ddd4j-quarkus-mq-core,...14 broker
    └── -Dquarkus.platform.testcontainers.docker.image=镜像
```

**关键配置**：

- 测试坐标：`io.quarkus:quarkus-junit`（Quarkus 3.31+ 官方）
- JUnit 4：`junit:junit` test 依赖（devservices 引用 `org.junit.rules.TestRule`）
- Secrets 注入：`MAVEN_USERNAME/MAVEN_PASSWORD` secrets → `~/.m2/settings.xml`（阿里云私有仓库）
- Docker reuse：早期方案已被 P4 取代；CI 默认禁止 reuse，fixture 自有自清理

## 4. 核心抽象

### 4.1 Auth Producer 模板（以 jwt 为例）

```java
@ApplicationScoped
public class JwtSubjectProvider implements Supplier<Subject> {
    @Inject JwtConfig config;
    
    @Override
    public Subject get() {
        try {
            JsonWebToken jwt = CDI.current().select(JsonWebToken.class,
                AuthenticatedLiteral.INSTANCE).get();
            return new JwtSubject(jwt.getName(), jwt.getGroups());
        } catch (Exception e) {
            return new UnauthenticatedSubject();
        }
    }
}
```

### 4.2 Sample Layered 架构（参考 ddd4j-boot）

```
sample-domain         → 实体 + 领域事件 + 值对象（纯 POJO，无 Quarkus 依赖）
sample-application    → Application Service + Use Case（依赖 domain，无 Quarkus 依赖）
sample-infrastructure → Repository 实现 + Entity 映射（依赖 panache）
sample-adapter        → JAX-RS Resource + DTO（依赖 web）
sample-client         → Feign/HTTP client + DTO（无 Quarkus 依赖）
sample-common         → 通用响应模型 + 异常（无 Quarkus 依赖）
```

## 5. 关键文件

```
ddd4j-quarkus/
├── ddd4j-quarkus-auth/
│   └── ddd4j-quarkus-auth-{jwt,satoken,shiro,security,license}/
├── ddd4j-quarkus-samples/
│   └── ddd4j-quarkus-sample-{api,auth-*,mq-*,layered,domain,app,client,adapter,infrastructure,common}/
├── CONTRIBUTING.md
└── .github/workflows/ci.yml
```

## 6. 测试策略

| 模块                                  | 测试类型                                              | 测试目标                                                                                 |
|---------------------------------------|-------------------------------------------------------|------------------------------------------------------------------------------------------|
| auth-jwt                              | `@QuarkusTest` + `@InjectMock`                        | 启动 + Provider 注入 + JWT 解析                                                          |
| auth-{satoken,shiro,security,license} | 直接 runtime fixture（按后端选择文件/内存等真实依赖） | License/JWT 已有直接 runtime fixture；其余行为在样例完成计划中补齐，不新增共同 auth 容器 |
| sample-layered                        | `@QuarkusTest`                                        | 分层架构端到端验证                                                                       |
| sample-app                            | JUnit `@Test`                                         | Application Service 单元测试                                                             |
| sample-domain                         | JUnit `@Test`                                         | 实体行为测试                                                                             |

## 7. 风险与缓解

| 风险                                                                   | 缓解                                                                                                                     |
|------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------|
| 4 个 auth 子模块没有共同 testcontainers 集成测试                       | 取消 `ddd4j-quarkus-auth-testcontainers`；按后端在各模块/样例使用直接 Quarkus runtime 验证                               |
| samples/auth-{satoken,security,shiro} 仅有 AuthResource、无 `src/test` | 保持 sample backlog 开放；Security sample 删除，Sa-Token/Shiro 补齐 login/status/me/role/permission/logout HTTP 生命周期 |
| samples/mq-{disruptor,kafka,rabbitmq} 仅有启动/Bean 注入测试           | 保持 sample backlog 开放；后续补齐 HTTP 创建订单、实际发布、真实 listener 消费和可观察投影的端到端断言                   |
| ddd4j-extension-pf4j 空壳未删除                                        | 登记为 P4 待办                                                                                                           |
| GitHub Actions secrets 不能用于 `if:` 条件                             | 通过 env 传递                                                                                                            |
| 阿里云私有仓库需 credentials                                           | ci.yml 注入 `MAVEN_USERNAME/MAVEN_PASSWORD` secrets                                                                      |

## 8. 验收标准

- [x] 5 个 auth 子模块 Producer 化完成
- [x] jwt 子模块 12 个测试方法通过
- [x] 7 个 sample 分层模块完整化
- [x] `.github/workflows/ci.yml` 三阶段（lint + build matrix + integration）
- [x] CONTRIBUTING.md 编写完整

## 9. 相关文档

- 总览 spec: [`./2026-08-05-quarkus-alignment-overview-design.md`](./2026-08-05-quarkus-alignment-overview-design.md)
- 实施计划: [`../plans/2026-08-08-p3-auth-samples-ci.md`](../plans/2026-08-08-p3-auth-samples-ci.md)
- auth/sample backlog 完成计划: [
  `../plans/2026-09-10-p3-auth-samples-completion.md`](../plans/2026-09-10-p3-auth-samples-completion.md)

## Sa-Token P1 装配验收（Quarkus）

当前 JDK 21 维护线复用 Ddd4j 3.0.x 的 Sa-Token 1.46.0 安全配置。应用可选启用
会话配置，提供 Redis DAO 与 `SubjectDataProvider`，并可显式提供原生 `StpInterface`。
真实 HTTP 请求中的原生角色和权限检查使用桥接后的授权数据。凭证缺失、无效、
注销和失效会话上的续期返回 HTTP 401，角色或权限不足返回 HTTP 403。
错误响应使用 Ddd4j `R` 格式，401 响应不包含原始令牌。

用真实 Redis 验证 JWT Simple 登录、账号体系隔离、Token 映射、Account-Session、
Token-Session 和 Last-Active。显式续期返回同一 Token 并延长四个键的 TTL，
注销清理对应键，旧 Token 随后无法鉴权和续期。

Quarkus 从 CDI 自动发现装配，并将 Sa-Token 临时存储绑定到 Vert.x 请求。
`ddd4j.auth.satoken.enabled=true` 启用会话配置，
`ddd4j.auth.satoken.annotation-interceptor-enabled=true` 启用 REST 端点注解检查。
业务可通过 CDI 提供原生 `SaTokenConfig`、`SaTokenDao`、
`SaJsonTemplate` 和授权数据源。访问同步 Redis DAO 的 REST 端点使用
Quarkus 工作线程，例如将资源类标记为 `@Blocking`。
