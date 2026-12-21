# ddd4j-quarkus 示例工程

从[商品交易实战](TRADE.md)开始，可以在同一套商品和订单上跟踪 HTTP 请求、校验、持久化、支付重试、事务回滚与查询投影。下表中的模块都在本仓编译。业务代码、映射文件与测试可以直接打开调试。框架依赖沿用本仓 DDD4J 3.0.x 和 Quarkus 平台。

## 在两条维护线上构建认证示例

先按仓库首页配置快照来源。以下命令从仓库根目录执行，构建脚本会选择当前分支的 Wrapper 并执行所选模块及其依赖的完整验证。

```bash
ddd4j-quarkus-samples/scripts/build-auth.sh satoken lite
ddd4j-quarkus-samples/scripts/run-auth.sh satoken lite
# 停止第一个进程后运行完整交易模式
ddd4j-quarkus-samples/scripts/build-auth.sh shiro trade
ddd4j-quarkus-samples/scripts/run-auth.sh shiro trade
```

两个参数分别取 `satoken` 或 `shiro`、`lite` 或 `trade`。原有 Maven 命令和 JWT 启动入口继续可用。订单历史、消息和文件校验的迁移注意事项见[兼容指南](../docs/MAINTENANCE-PARITY.md)。

## 十个共享模块

| 模块 | 要调试的业务行为 |
|---|---|
| [ddd4j-quarkus-sample-client](ddd4j-quarkus-sample-client) | 下单的规格和数量、支付请求、查询参数和返回值 |
| [ddd4j-quarkus-sample-domain](ddd4j-quarkus-sample-domain) | 商品与规格、成交价快照、支付与履约状态、租户仓储和 RBAC |
| [ddd4j-quarkus-sample-app](ddd4j-quarkus-sample-app) | 同步与响应式用例、命令执行器、查询处理器、投影和集成事件 |
| [ddd4j-quarkus-sample-bootstrap](ddd4j-quarkus-sample-bootstrap) | 装配交易运行时、授权目录和应用生命周期，验证架构与完整用例 |
| [ddd4j-quarkus-sample-infrastructure-common](ddd4j-quarkus-sample-infrastructure-common) | 关系表、行与聚合互转、仓储作用域、同步适配器选择 |
| [ddd4j-quarkus-sample-infrastructure-jpa](ddd4j-quarkus-sample-infrastructure-jpa) | 用 EntityManager 恢复主从记录并锁定待修改订单 |
| [ddd4j-quarkus-sample-infrastructure-mybatis](ddd4j-quarkus-sample-infrastructure-mybatis) | 通过会话和 XML 映射读写同一套商品与订单表 |
| [ddd4j-quarkus-sample-infrastructure-mybatisplus](ddd4j-quarkus-sample-infrastructure-mybatisplus) | 用 MyBatis-Plus 仓储接入相同的交易契约 |
| [ddd4j-quarkus-sample-infrastructure-panache](ddd4j-quarkus-sample-infrastructure-panache) | 四个交易宿主共用的 CDI 行仓储和 JTA 事务 |
| [ddd4j-quarkus-sample-infrastructure-r2dbc](ddd4j-quarkus-sample-infrastructure-r2dbc) | 每次订阅绑定连接，成功提交，异常或取消回滚 |

[adapter-http](ddd4j-quarkus-sample-adapter-http) 承接上述模块的 HTTP 协议和 JAX-RS 资源。分层订单的 REST、异常映射、仓储和 /hello 都在 layered，通用响应契约位于 client。两个示例共享 client、domain 和 app 的 Maven 模块，各自使用独立的业务包。

## 八个可运行的商品交易示例

使用 JDK 21 和仓库的 `./mvnw-quarkus`，从仓库根目录执行。前四个应用默认用进程内 H2。后四个使用独立 MySQL，提供[一条命令启动应用和数据库](STORES.md)的方式。启动与测试都只使用独立的示例库。每个宿主默认监听回环地址。

| 选择 | 模块 | 端口与业务根路径 | 验证重点 |
|---|---|---|---|
| 普通交易 | [panache](ddd4j-quarkus-sample-panache) | `8091/api` | 充血查询、商品与成交快照、支付重试、租户隔离 |
| 读写分离 | [cqrs](ddd4j-quarkus-sample-cqrs) | `8092/orders/trade` | 命令总线、显式投影、版本历史和 JTA 回滚 |
| Sa-Token | [satoken](ddd4j-quarkus-sample-satoken) | `8093/orders/trade` | Vert.x 请求上下文、角色权限和令牌失效 |
| Shiro | [shiro](ddd4j-quarkus-sample-shiro) | `8094/orders/trade` | Realm、会话恢复和请求结束后的主体清理 |
| JPA | [jpa](ddd4j-quarkus-sample-jpa) | `8095/api` | 容器管理的实体管理器、JTA 和加锁查询 |
| MyBatis | [mybatis](ddd4j-quarkus-sample-mybatis) | `8096/api` | 本地会话、XML 映射与租户范围 |
| MyBatis-Plus | [mybatisplus](ddd4j-quarkus-sample-mybatisplus) | `8097/api` | MyBatis-Plus 拦截器、审计字段和事务 |
| R2DBC | [r2dbc](ddd4j-quarkus-sample-r2dbc) | `8098/api` | 从 HTTP 订阅到 MySQL 的非阻塞事务、取消与回滚 |

模块名统一使用 `ddd4j-quarkus-sample-` 加表中后缀。交易应用 `satoken`、`shiro` 复用 [auth-common](ddd4j-quarkus-sample-auth-common)。[testkit](ddd4j-quarkus-sample-testkit) 只用于测试。两个认证模块各自支持[轻量认证和完整交易](#认证应用的两种构建方式)。

升级已有示例时，更新启动配置、客户端路径和订阅方。交易入口只识别表中的新地址，环境变量统一使用 `TRADE_` 前缀，MySQL 示例使用专用库 `ddd4j_trade`。Panache 订单事件写入主题 `trade.orders`，事件类型为 `trade.order-placed`。旧库和既有消息不会自动迁移。

```bash
./mvnw-quarkus -B -U -pl :ddd4j-quarkus-sample-panache,:ddd4j-quarkus-sample-cqrs,:ddd4j-quarkus-sample-satoken,:ddd4j-quarkus-sample-shiro,:ddd4j-quarkus-sample-jpa,:ddd4j-quarkus-sample-mybatis,:ddd4j-quarkus-sample-mybatisplus,:ddd4j-quarkus-sample-r2dbc -am verify -DskipTests=false
python3 -B ddd4j-quarkus-samples/scripts/verify-trade-runners.py
```

脚本逐个启动已打包的应用，使用随机端口和临时账号口令，核对业务响应后关闭进程。只验证单个应用可加 `--host panache`、`--host cqrs`、`--host satoken`、`--host shiro` 或指定新的存储入口，例如 `--host r2dbc`。MySQL 示例在同一个临时数据库上重启应用并核对交易快照。手动调试、接口、错误路径、可选 MySQL 验证和源码导航见[商品交易实战](TRADE.md)。

## 分层订单与消息实战

26 个模块中有 13 个共享模块和 13 个可独立打包的应用。除了上述 8 个交易应用，[分层订单和三种消息应用](ORDERS.md) 可单独构建和启动。它们默认监听 127.0.0.1:8080，建议逐一启动。分层订单使用应用查询参数 `OrderQuery`，充血查询见交易应用的 [TradeService](ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/TradeService.java)。

| 模块 | 运行方式 | 验证重点 |
|---|---|---|
| [layered](ddd4j-quarkus-sample-layered) | layered 或 layered-panache | 订单生命周期和数据库回滚 |
| [mq-disruptor](ddd4j-quarkus-sample-mq-disruptor) | mq-disruptor | 进程内消息投递 |
| [mq-kafka](ddd4j-quarkus-sample-mq-kafka) | mq-kafka | Kafka 消费组与消息投影 |
| [mq-rabbitmq](ddd4j-quarkus-sample-mq-rabbitmq) | mq-rabbitmq | Topic Exchange 和小写标签 |

## 认证应用的两种构建方式

每个后端只选一个模块。先用 `satoken` 或 `shiro` 验证会话，再切换到同一模块的交易入口。使用 JDK 21，在仓库根目录执行下列命令。

| 构建 | 登录与注销 | 运行包 | 默认端口 |
|---|---|---|---|
| 默认交易 | JSON 账号及口令，注销返回 204 | `target/quarkus-app/quarkus-run.jar` | 8093 或 8094 |
| `-Pauth-lite` | 纯文本用户标识，注销返回成功 JSON | `target/auth-lite/*-runner.jar` | 8080 |

```bash
hosts=:ddd4j-quarkus-sample-satoken,:ddd4j-quarkus-sample-shiro
./mvnw-quarkus -B -ntp -pl "$hosts" -am clean verify -DskipTests=false
set -eo pipefail
./mvnw-quarkus -B -ntp -Pauth-lite -pl "$hosts" -am clean verify -DskipTests=false 2>&1 | tee auth-package.log
python3 -B scripts/verify-quarkus-log.py --reject-settings-problems auth-package.log
./scripts/verify-auth-runners.sh auth-package.log
./ddd4j-quarkus-samples/scripts/run-auth.sh satoken lite
```

也可换成 `shiro lite`。两个轻量应用默认共用 8080，逐个启动或通过 `QUARKUS_HTTP_PORT` 指定其他端口。普通 `clean` 会清理整个 target，因此需要同时保留两种包时先构建交易包。轻量模式的输出和 Surefire 报告均在 `target/auth-lite` 下。请使用仓库的 `mvnw-quarkus`，它会把 `-Pauth-lite` 同步给 Quarkus 的测试依赖解析器。IDE 手工配置 Maven 时同时设置 `-Pauth-lite -Dddd4j.auth.lite=true`。轻量构建只用于运行示例，不要发布到共享制品仓库。

运行 `./ddd4j-quarkus-samples/scripts/run-auth.sh satoken trade` 或 `shiro trade` 前，按[交易指南](TRADE.md#两种真实会话)配置账号。交易模式拒绝仅提交用户标识的登录请求，四个会话查询接口返回当前交易成员的真实授权。轻量模式不包含商品交易路由、Panache 和 H2。切换模式需要选择对应产物，运行时配置不能把交易包切换到轻量登录。

[共享查询](ddd4j-quarkus-sample-auth-common/src/main/java/io/ddd4j/quarkus/sample/auth/common/SessionQueries.java)通过 SubjectKit 读取当前请求。构建时仅加载 [轻量登录](ddd4j-quarkus-sample-auth-common/src/lite/java/io/ddd4j/quarkus/sample/auth/common/DemoAuthenticationResource.java) 或 [交易登录](ddd4j-quarkus-sample-auth-common/src/trade/java/io/ddd4j/quarkus/sample/auth/common/AuthenticationResource.java) 中的一种。Sa-Token 和 Shiro 各自只注册一套后端。

### 轻量认证请求

认证示例使用真实 Quarkus HTTP 服务和后端会话，通过 `SubjectKit` 登录、查询身份、授权与注销：

| 示例                                | 令牌传递                                                       | 授权数据                                                    |
|-------------------------------------|----------------------------------------------------------------|-------------------------------------------------------------|
| `ddd4j-quarkus-sample-satoken` | 请求头 `satoken: <token>`                                      | `SubjectDataProvider` 提供 `user` 角色、`profile:read` 权限 |
| `ddd4j-quarkus-sample-shiro`   | 请求头 `X-Session-Id: <token>`，token 为 Shiro 原生 Session ID | Shiro Realm 提供 `user` 角色、`profile:read` 权限           |

两例的 `POST /auth/login` 均接收 `text/plain` 的 userId，如 `alice`。
Sa-Token 演示上游已完成身份校验后的会话创建。Shiro 只允许演示账号
`alice` 和 `bob`，其他账号返回 403。服务端每次启动时为这两个账号分别生成临时凭据，
仅用于本地 Realm 校验，不返回客户端。真实业务必须接入
账号凭证校验与权限数据源，不能把仅提交 userId 当作生产认证。

登录响应包含非空 `token`。后续请求携带对应请求头：

- `GET /auth/status`：`login`。
- `GET /auth/me`：`authenticated`、`loginId`、`userId`；匿名时只有 `authenticated=false`。
- `GET /auth/check/role?role=user`：`has=true`；`admin` 返回 false。
- `GET /auth/check/permission?permission=profile:read`：`has=true`；`admin:write` 返回 false。
- `POST /auth/logout`：撤销当前会话；原 token 后续不能恢复身份。

Sa-Token 上下文存储绑定真实 Vert.x 请求；Shiro 在每个资源方法调用内恢复会话，
通过 Shiro `Subject.execute` 在正常/异常出口恢复线程状态。

两种模式都执行 `src/session-test/java` 中的 AuthJourneyTest，检查匿名访问、伪造令牌、授权正反例、注销、交错用户和异常后的上下文恢复。默认交易模式额外执行 TradeAuthorizationTest。轻量运行脚本逐一检查独立进程、路由隔离、重复文件和包大小，Sa-Token 上限 50 MiB，Shiro 上限 55 MiB。

## 原生 JWT 登录与订单授权

[独立启动和验证](ddd4j-quarkus-sample-jwt/README.md)覆盖轻量身份、撤销、跨租户拒绝和订单交易。
应用从 Sa-Token、Shiro 和原生 JWT 中选择一种。[Spring Security 迁移说明](../docs/MIGRATION-auth-security-to-satoken.md)。
