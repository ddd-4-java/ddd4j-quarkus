# P3 — Auth / Samples / CI/CD 设计

- 日期: 2026-08-08
- 作者: ddd-4-java
- 状态: 设计已确认 / 原始基线已对齐；历史 deferred backlog 已校正
- 范围: ddd4j-quarkus-{auth,samples} + .github/workflows/ci.yml + CONTRIBUTING.md
- 涉及模块: 5 个 auth 子模块 + 14 个 sample 子模块 + CI 工作流

## 2026-12-17 分层订单与消息应用合并

当前以 25 个示例模块为准。原 api、adapter、infrastructure 的入口和测试归入 layered，common 的契约和测试归入 client，保留 Java 包及 HTTP 协议。分层订单默认走内存，使用 panache 配置时由 CDI 选择同一个接口的 H2 实现。验收覆盖 /hello、订单生命周期、跨事务读回和回滚。
共享层只提供使用中的认证和投影装配，两个认证应用保持双模式。三种消息应用复用订单和消费投影，保留各自事件类名、主题和标签。创建订单不得直接更新消费投影，真实监听器消费后可用订单 ID 查询。每个应用必须独立打包，在隔离端口验证成功及失败路径。
全仓与轻量模式分别冷启动 Maven 仓库。保留既有具名测试、交易重启、认证包体积、BOM、Javadoc 和日志门禁。下文保留早期设计作为迁移记录。

## 2026-12-16 商品交易共享层迁移

沿用上游 `ddd4j-samples` 的 client、domain、app、bootstrap 与 infrastructure-{common,jpa,mybatis,mybatisplus,panache,r2dbc}，模块前缀为 `ddd4j-quarkus-sample-`。保留本仓已有订单、认证、消息和四个交易入口及原有测试。Java 21 与 DDD4J 3.0.x 由本仓管理。运行包不再依赖旧版 `ddd4j-sample-order-*`。

- 同一套商品、成交快照、支付凭据、履约、取消和 RBAC 规则供各宿主使用。共享 HTTP 适配器只保留本仓所用协议。控制器不直接编辑聚合或分派仓储。
- 同步运行时只装配一种持久化实现。Panache 使用 CDI 和 JTA，保留订单、历史、Outbox 一起回滚的断言。JPA、MyBatis 和 MyBatis-Plus 单独验证真实仓储。R2DBC 在订阅内绑定连接，验证错误、取消和租户隔离。
- 保留四个宿主的 HTTP 契约、拒绝路径、原有分层订单与独立认证、消息测试。新增支付后履约再重放的断言，重复请求重放首次确认结果，不同幂等键拒绝。提供可复现的构建、启动和逐层调试步骤。

### 四个独立的 MySQL 交易应用

在原有四个交易入口之外增加 `jpa`、`mybatis`、`mybatisplus` 和 `r2dbc`。每个模块均能独立打包为 Quarkus fast-jar，使用独立端口、同一套 `/api` 交易契约与专用 MySQL 库。提供一条命令启动应用和隔离数据库，也允许为独立进程显式指定专用示例库。默认不接入开发或生产数据库。

- 三个同步入口各自只打包一个仓储实现，通过 CDI 注入连接池和事件发布器。JPA 使用 Quarkus 管理的持久化单元和 JTA，两个 MyBatis 入口沿用各自的本地事务。停机时释放应用持有的资源。
- R2DBC 直接使用响应式服务，从 HTTP 到数据库保持订阅与取消传播，禁止 HTTP 处理器阻塞等待或转调同步仓储。
- 使用相同的真实 HTTP 请求验收商品维护、批量修改回滚、交易快照、金额、租户隔离、支付重放、履约和取消。对打包产物另做实际启动、重启读回与仓储依赖检查。保留原有入口、测试及报告要求。

### 每个认证后端提供两种构建方式

`satoken` 与 `shiro` 各自吸收原独立认证示例。默认生成交易 fast-jar，使用 JSON 账号凭据、交易角色和租户校验，拒绝纯用户标识登录，注销返回 204。显式 `-Pauth-lite` 构建独立 uber-jar，保留文本标识登录、原会话头、身份与权限查询、注销成功响应。轻量包不包含交易入口、持久化实现和测试探针。两种构建产物及测试报告分开存放。

默认全仓验证必须实际执行两套 AuthJourneyTest 的四项会话及异常隔离测试和两个 TradeAuthorizationTest。轻量 CI 另跑原有四项会话测试及独立进程验证，保留 Sa-Token 50 MiB、Shiro 55 MiB 预算和重复文件约束。完整应用继续执行八个入口的 HTTP 验收。

### 交易应用命名与 Panache 装配合并

应用模块统一以 `ddd4j-quarkus-sample-` 加技术或运行方式命名，八个后缀为 `panache`、`cqrs`、`satoken`、`shiro`、`jpa`、`mybatis`、`mybatisplus`、`r2dbc`。共享身份与测试代码分别进入 `auth-common` 和 `testkit`。两种认证方式按以下双模式约定交付。保留端口、交易行为、失败路径和全部测试。

Panache 事务与持久化资源合并到 `infrastructure-panache`，应用服务与 HTTP 入口由 `bootstrap` 装配，通过端口连接事务和 Outbox。基础设施不得依赖应用、HTTP 或启动层。四个 MySQL 应用不得传递引入 Panache 实现。

普通交易和四个 MySQL 应用继续使用 `/api`，其余三个应用的交易前缀统一为 `/orders/trade`。同步迁移主题、事件、配置、脚本及测试资源名，保留字段语义、幂等键、租户边界和事务断言。使用隔离示例库，禁止改写已有数据库。验收核对具名方法、八个应用独立启动、四个 MySQL 应用重启持久化、依赖隔离和空缓存全仓构建。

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

全仓和轻量认证都必须执行 SaTokenHttpRedisTest 的五个用例。默认由 Quarkus
测试资源启动独立的 Redis 7.4 容器并等待 PONG，结束时只关闭自身容器。
传入 `-Dddd4j.test.redis.port` 时使用本机指定的测试实例。无法启动或连接
Redis 时构建失败，不允许跳过或降级为内存 DAO。

用真实 Redis 验证 JWT Simple 登录、账号体系隔离、Token 映射、Account-Session、
Token-Session 和 Last-Active。显式续期返回同一 Token 并延长四个键的 TTL，
注销清理对应键，旧 Token 随后无法鉴权和续期。

Quarkus 从 CDI 自动发现装配，并将 Sa-Token 临时存储绑定到 Vert.x 请求。
`ddd4j.auth.satoken.enabled=true` 启用会话配置，
`ddd4j.auth.satoken.annotation-interceptor-enabled=true` 启用 REST 端点注解检查。
业务可通过 CDI 提供原生 `SaTokenConfig`、`SaTokenDao`、
`SaJsonTemplate` 和授权数据源。访问同步 Redis DAO 的 REST 端点使用
Quarkus 工作线程，例如将资源类标记为 `@Blocking`。

## Sa-Token P2 数据权限与审计

- 显式启用后，登录使用服务端授权的 `AuthPrincipal`。租户来自 `profile["tenant_id"]`，
  应用与用户来自 `appId` 和 `userId`。同一账号的多次登录使用独立令牌，各自绑定 Token-Session。
- 当前请求只有在令牌有效且具备完整身份时，才能建立可信的数据上下文。通过数据权限 SPI 校验
  `tenant`、`application` 和 `user`；未知数据类型默认拒绝。
- 对照会话身份校验客户端声明的 `X-Tenant-Id`、`X-App-Id` 和 `X-User-Id`。目标冲突返回
  HTTP 403，缺失、无效或撤销的凭证访问受保护端点返回 401。
- 审计采集真实会话的三个标识、HTTP 方法、可用的注册路由或处理方法、最终响应状态。
  使用真实 HTTP 和 Redis 回归同一账号跨租户与应用的隔离、越权拒绝和审计脱敏。

通过 `ddd4j.auth.satoken.data-context-enabled=true` 启用，并引入
`ddd4j-quarkus-data-datascope`。数据权限 CDI Bean 可由应用覆盖。
REST 端点使用同步 Redis DAO 时运行在工作线程，例如使用 `@Blocking`。
数据查询使用 `SaTokenDataIdentity.current()` 获取可信标识，Vert.x 请求结束时
发布 `SaTokenDataAccessAudit`，由 CDI `@Observes` 监听。

## 2026-12-15 补充验收范围 · Quarkus 商品交易

沿用 feature/4.0.x 的 JDK 21、Quarkus 平台和同线 DDD4J 3.0.x 业务契约。新增普通、CQRS、Sa-Token 和 Shiro 四个可独立运行的商品交易入口。原有分层订单、认证小包、MQ 示例及其门禁保持有效。

- 复用商品、订单、命令、查询、领域事件和 HTTP 契约。宿主装配 CDI 行仓储与当前租户，以一次 JTA 事务覆盖主从写入或加锁变更。跨租户不能读写，重复业务键和明细落库失败不得留下半个聚合。
- 以真实 HTTP 请求验证商品与规格、成交价快照、支付金额与幂等键、重复支付、取消、履约、错误状态和拒绝路径。只在成功提交后观察交易事件。
- CQRS 命令、投影重建和投影查询分别验收。两个认证入口使用真实会话和租户成员授权，验证匿名、权限不足、登出及用户隔离。
- 本机演示用隔离内存库。展示外部数据库接入边界，不连接已有业务库执行建表或写入。整理四个宿主的启动、请求和验收说明，区分本地验证、CI 和生产结论。

商品维护沿用新版参考接口。按名称和状态分页、按编码批量读商品，改名、上下架、批量加规格与调价、移除规格、逻辑删除均限定在当前租户。禁止空规格和分数分值，批量修改失败不保留部分结果。订单展示成交快照。CQRS 单笔订单读取显式投影，管理列表按参考实现读取当前状态。

CQRS 宿主同时演示本仓 EventStore。订单首次入库和有效状态变更时在原 JTA 事务中追加交易状态事件，按租户和订单号读取有序历史。失败、重复请求和其他租户不能新增或读取不属于该操作的事件。订单主表仍承担写模型，事件流用于状态回放，与显式查询投影分开。兼容既有 ddd4j_stored_event 表和上游独立事件表同时被 Hibernate 发现。

普通宿主除默认 H2 外提供隔离的 MySQL 8.4 容器测试。复用同一批 HTTP、事务、并发和 Outbox 断言，测试应核对实际数据库产品，不能用 H2 结果代替。独立进程验收从四个 fast-jar 启动并核查交易结果。
