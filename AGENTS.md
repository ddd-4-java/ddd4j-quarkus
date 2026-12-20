# 框架工程协作规范

## Quarkus 新项目与业务变更

当前 feature/3.3.x 使用 JDK 17、DDD4J 2.0.x.20260630-SNAPSHOT。先核对 [POM](pom.xml) 和[宿主样例](ddd4j-quarkus-samples/README.md)。可用时读取 `ddd4j-development`。当前主仓 2.0.x 的生成模板采用 JDK 17。这里只复用其业务标准，依赖、包名、Wrapper 和接线以本仓 JDK 17 对应版本为准。

从 [OrderApplicationService](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationService.java) 追踪支付。[Order](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/order/model/aggregate/Order.java) 校验状态并登记事件。[OrderQuery](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/order/query/OrderQuery.java) 是现有应用层查询参数对象，不能直接当作已注册的充血 Query。

[OrderRepositoryImpl](ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java) 展示 Panache 的实体读写。新业务先查本线数据适配器，用容器管理的行仓储和当前租户在 JTA 内绑定。涉及多项写入时用单一事务覆盖它们，避免在聚合中调用静态查询或访问 CDI。领域测试说明事件入队，不能据此认定事务已提交或消息已送达。

### 八条核心设计原则

| 编号 | 开发要求 |
|---|---|
| DDD4J-01 | **聚合根表达业务行为。** 聚合继承 `AggregateRoot<ID>` 并实现 `id()`。把状态转换和不变量放回聚合，值对象、明细和 DTO 按各自职责建模。 |
| DDD4J-02 | **声明业务查询。** 具体 Query 继承 `Query<M>`，用有值的同名属性表达普通条件。区分取首条、严格唯一、分页与投影查询。 |
| DDD4J-03 | **按表结构复用基础实体。** 先核对主键生成、租户、审计和逻辑删除，再选择技术基类。ORM 注解留在持久化行。 |
| DDD4J-04 | **复用对应的聚合仓储。** 领域端口只表达业务需求。技术接口按需继承该端口与本技术的 `*AggregateRepository`，实现类继承对应 `BaseRepositoryImpl` 并实现技术接口。 |
| DDD4J-05 | **由框架接通充血模型和充血查询。** 资源就绪后由适配器注册。同步模型按类型、查询按具体 Query 反查实例。事务局部实例只在回调内可见，响应式实例跟随订阅。 |
| DDD4J-06 | **普通 CRUD 从空实现起步。** 先用默认映射和父类方法。只补当前数据访问技术需要的资源、SQL 或特殊转换。 |
| DDD4J-07 | **按业务需要加载关联并界定事务。** 可选关联按页批量 `fill`，决定业务是否合法的明细在返回聚合前完整恢复。事务覆盖同一租户下的读、锁、主从写入和失败回滚。 |
| DDD4J-08 | **同一领域模型接入不同技术。** 宿主负责资源、上下文、事务和生命周期，适配器负责映射及调用形式。保持规则、参数含义、错误和可观察结果一致。 |

### 十条审查标准

| 编号 | 合并前核对 |
|---|---|
| R01 | 普通仓储能否留空？ |
| R02 | 声明查询字段能否得到正确结果？ |
| R03 | 业务变化能否用聚合方法表达？ |
| R04 | 是否选对了实体和仓储基类？ |
| R05 | 泛型、映射与注册是否重复实现？ |
| R06 | 关联读取是否按需且成批？ |
| R07 | 事务、租户和失败行为是否一致？ |
| R08 | 换 ORM 或 Runtime 是否要重写业务？ |
| R09 | **新增抽象减少了下游哪些工作？** |
| R10 | 新开发者能否只照样例完成业务？ |

### 交付证据

- [OrderDomainTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain/src/test/java/io/ddd4j/quarkus/sample/domain/order/OrderDomainTest.java) 检查 `payShouldTransitionToPaidAndRegisterEvent`、`payShouldRejectNonCreatedOrder`。
- [OrderApplicationServiceTest](ddd4j-quarkus-samples/ddd4j-quarkus-sample-app/src/test/java/io/ddd4j/quarkus/sample/app/order/service/OrderApplicationServiceTest.java) 检查 `payOrderShouldTransitionStatusToPaid`、`getOrderShouldThrowWhenOrderMissing`。

[分层订单与消息应用](ddd4j-quarkus-samples/ORDERS.md) 需验证 shouldExposeHello、shouldRunCompleteOrderLifecycleAcrossAllStates、shouldCommitAndRollbackWithPanache 及三个 Broker 各自的 httpOrderReachesConsumerWithSamePayload。执行 `python3 -B ddd4j-quarkus-samples/scripts/verify-order-runners.py` 检查两个运行配置和三个独立消费者。事务完成回调失败也必须阻断验收。

[商品交易实战](ddd4j-quarkus-samples/TRADE.md) 的八个入口与五种存储实现还需要下列执行证据。

- JPA、MyBatis、MyBatis-Plus 分别执行各自的 TradePersistenceTest。Panache 通过 PanacheTradeTest 执行同名的 `shouldPersistTheSameTradeAcrossTransactions`，另核对 `shouldReplayFirstPaymentAfterFulfillmentAndRejectAnotherKey`。
- bootstrap 的 R2dbcTradeTest 核对 `cancellationRollsBackParentAndSkuAndKeepsQueryScope` 和 `reactivePaymentSnapshotSurvivesCancellation`。
- 四个独立 MySQL 应用分别在 JpaTradeTest、MybatisTradeTest、MybatisPlusTradeTest 和 R2dbcTradeTest 中执行 `shouldCompleteTradeThroughMySqlHttpApi`。打包后运行 `python3 -B ddd4j-quarkus-samples/scripts/verify-trade-runners.py`，检查真实交易、持久化实现和重启读回。
- CQRS 执行 `shouldRollbackOrderHistoryAndOutboxWhenFinalStepFails`。Sa-Token 与 Shiro 的交易宿主分别执行 `shouldEnforceTenantAndPermissionsAcrossAuthenticatedRequests`。

Sa-Token 与 Shiro 的默认交易模式和 `-Pauth-lite -Dddd4j.auth.lite=true` 均须执行 AuthJourneyTest 的 loginShouldRestoreOnlyItsOwnSessionAndLogoutShouldRevokeToken、interleavedSessionsAndExceptionalRequestShouldRemainIsolated。轻量模式单独读取 `target/auth-lite/surefire-reports`，用 `scripts/verify-auth-runners.sh` 核对运行包与原有体积预算。

核对支付接受、拒绝、保存结果以及查无订单。新增封装需指明替调用方省去的资源或映射步骤。首次接入还要检查 CDI 发现、JTA 失败回滚和数据源配置。 在合并请求中给出变更前后的调用、首次接入命令和未验证的场景。将本项目的实际装配点与失败用例保留到下游指南，不能把宿主测试视为所有业务都已验收。

`python3 scripts/verify-project-standards.py` 检查版本、文档与用例来源。按[本线 CI](.github/workflows/ci.yml) 用 `./mvnw` 运行构建后，再执行 `python3 scripts/verify-project-standards.py --reports`。替换样例时先补齐等价行为与断言，再同步指南和具名门禁。

## Java 类型统一规范（所有分支）

- 本框架所有版本分支严禁声明 Java `record` 类型，范围包含生产源码、测试、示例、局部类型与嵌套类型。
- 值对象和 DTO 使用普通类；需要不可变语义时使用 `final` 类与 `private final` 字段，保持各 JDK 分支的类型布局一致。
- 从 record 迁移时保留构造器校验、组件访问方法、值相等性、哈希值、字符串表示、泛型、接口及序列化契约；嵌套类型显式保留 `static` 语义。
- JSON 类型显式声明属性及构造器映射；字段校验和接口文档注解按适用位置保留。禁止依赖 Record 反射或 record pattern。
- 提交前扫描当前分支所有受 Git 管理的 Java 文件并验证不存在 record 声明，执行受影响类型及 JSON/校验链路测试；报告构建和测试的实际限制。

执行门禁：`python3 scripts/check_no_records.py`；扫描器自测：`python3 -m unittest discover -s scripts -p test_check_no_records.py`。
