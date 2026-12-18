# 在 Quarkus 中跑通一笔商品交易

这组示例从一家茶店开始。商户把一款茶礼的单盒规格定价为 1250 分，顾客购买两盒。下单后即使商品改名或调价，订单仍以 2500 分确认支付。普通宿主适合跟踪完整写入，CQRS 宿主展示写入成功后读侧何时可见，两个认证宿主展示谁可以操作这笔订单。

## 构建和启动

在 `ddd4j-quarkus` 根目录使用 JDK 21 和 Maven Wrapper。依赖使用本仓配置的 DDD4J 3.0.x SNAPSHOT 仓库。第一次拉取需要已有的 Maven 访问配置。可先只构建普通宿主。

```bash
./mvnw-quarkus -B -U -pl :ddd4j-quarkus-sample-panache -am verify -DskipTests=false
java -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-panache/target/quarkus-app/quarkus-run.jar
```

使用[总览中的命令](README.md)可以一次构建八个应用。JPA、MyBatis、MyBatis-Plus、R2DBC 的独立启动方法见 [MySQL 交易实战](STORES.md)。下面介绍四个 Panache 入口。把路径中的 `sample-panache` 换成 `sample-cqrs`、`sample-satoken` 或 `sample-shiro` 即可分别启动。fast-jar 必须保留整个 `target/quarkus-app` 目录。四个应用的 H2 数据和会话独立。切换宿主后重新建商品和订单。示例启用自动建表，请保持默认内存库并清除本地数据源覆盖，禁止指向存量库。

## 先看 Panache 入口和事务

普通交易、CQRS 和两个认证应用共用一套装配。[PanacheTransactionProducer](ddd4j-quarkus-sample-infrastructure-panache/src/main/java/io/ddd4j/quarkus/sample/infrastructure/panache/PanacheTransactionProducer.java) 将行仓储接入 JTA，并为订单历史发出写入通知。只有引入该适配器时，[索引配置](ddd4j-quarkus-sample-infrastructure-panache/src/main/resources/META-INF/microprofile-config.properties) 才把共享装配和 Outbox 实现纳入 CDI 扫描。启动层通过 `TradeSession.Transactions` 和 `MQOutboxStore` 组装交易服务。

```mermaid
flowchart TD
    A[HTTP 请求] --> B{启用认证的宿主}
    B -->|是| C{会话、租户、权限}
    C -->|拒绝| D[401 或 403]
    B -->|否| E[TradeResource]
    C -->|允许| E
    E --> F[TradeApi 或 TradeCqrs]
    F --> G[TradeService]
    G --> H[PanacheTradeSession.managed]
    H --> I[在 JTA 内绑定商品和订单仓储]
    I --> J[聚合、明细与状态写入]
    J -->|CQRS 的有效订单写入| K[同步追加状态事件]
    J -->|下单| L[向 Outbox 追加集成事件]
    K --> M{事务完成}
    L --> M
    J --> M
    M -->|异常| N[一起回滚并释放仓储作用域]
    M -->|提交| O[发布本地领域事件]
    O --> P[按请求重建订单查询投影]
```

| 阅读位置 | 责任和可观察结果 |
|---|---|
| [普通入口](ddd4j-quarkus-sample-panache/src/main/java/io/ddd4j/quarkus/sample/panache/PanacheTradeResource.java) | 继承本仓商品、下单、支付、取消、履约端点，直接查询已提交的数据 |
| [共享装配](ddd4j-quarkus-sample-bootstrap/src/main/java/io/ddd4j/quarkus/sample/bootstrap/TradeConfiguration.java) | 复用 TradeService、命令和查询总线。HTTP 使用平台 Jackson，Outbox 的事件信封使用上游 MQ 所需的 Jackson 3 |
| [事务与注册](ddd4j-quarkus-sample-infrastructure-panache/src/main/java/io/ddd4j/quarkus/sample/infrastructure/panache/PanacheTradeSession.java) | 在 JTA 事务内按租户绑定商品与订单行仓储。退出事务回调时恢复上层查询作用域 |
| [商品查询和维护](ddd4j-quarkus-sample-adapter-http/src/main/java/io/ddd4j/quarkus/sample/adapter/http/jaxrs/TradeResource.java) | 处理查询、批量取商品、编辑和删除。经 TradeApi 或 TradeCqrs 交给应用层 |
| [商品编辑规则](ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/goods/model/GoodsSpu.java) | 聚合检查规格唯一性、价格和至少保留一个规格。订单保留成交时的明细和价格 |
| [订单仓储](ddd4j-quarkus-sample-infrastructure-panache/src/main/java/io/ddd4j/quarkus/sample/infrastructure/panache/repository/impl/PanacheTradeOrderRepositoryImpl.java) | 按租户与订单号加载并锁定订单，保存实付金额、支付键摘要和确认快照。写入成功后在同一事务内通知历史记录器 |
| [CQRS 入口](ddd4j-quarkus-sample-cqrs/src/main/java/io/ddd4j/quarkus/sample/cqrs/TradeReadModelResource.java) 和 [状态历史](ddd4j-quarkus-sample-cqrs/src/main/java/io/ddd4j/quarkus/sample/cqrs/OrderHistory.java) | 展示同事务事件存储、按版本回读、显式重建进程内订单投影三种独立行为 |
| [认证入口](ddd4j-quarkus-sample-auth-common/src/trade/java/io/ddd4j/quarkus/sample/auth/common/AuthorizedTradeResource.java) | 校验登录、服务端成员关系和会话后端权限，未知操作默认拒绝 |
| [共享测试](ddd4j-quarkus-sample-testkit/src/main/java/io/ddd4j/quarkus/sample/testkit/TradeJourney.java) | 普通、CQRS 和两种认证入口都从真实 HTTP 检查商品、订单、金额、异常路径 |

## 普通交易

在另一个终端执行。普通 Panache 应用使用 8091，四个 MySQL 应用分别使用 8095 至 8098，将第一行的端口换成对应值。重复执行时换用未占用的业务编码或重新创建隔离示例库。

```bash
base=http://127.0.0.1:8091/api
trade_request() {
  curl -sS -w '\nHTTP %{http_code}\n' -H 'Content-Type: application/json' \
    -H 'X-Tenant-Id: east' "$@"
}

trade_request -X POST "$base/goods/tea" \
  -d '{"shopId":7,"spuName":"茶礼","skuCode":"tea-a","skuName":"单盒","salePriceCent":1250}'
trade_request "$base/goods/tea"
trade_request -X POST "$base/orders/A1" \
  -d '{"shopId":7,"items":[{"skuCode":"tea-a","quantity":2}]}'
trade_request -X PUT "$base/goods/tea/skus/prices" -d '{"prices":{"tea-a":1500}}'
trade_request "$base/orders/A1"
```

商品建档和下单分别返回 201。订单的 `grossAmountCent` 为 2500，`items[0].unitPriceCent` 仍为 1250。新建另一笔两盒订单会按新价格计算 3000 分。接着检查缺少请求键、金额不符、正确支付、重复提交和履约后的回执。

```bash
trade_request -X POST "$base/orders/A1/payment" -d '{"paidAmountCent":2500}'
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a1' -d '{"paidAmountCent":3000}'
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a1' -d '{"paidAmountCent":2500}'
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a1' -d '{"paidAmountCent":2500}'
trade_request -X POST "$base/orders/A1/fulfill"
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a1' -d '{"paidAmountCent":2500}'
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: another-key' -d '{"paidAmountCent":2500}'
trade_request "$base/orders/A1"
trade_request -X POST "$base/orders/A1/cancel"
curl -i -H 'X-Tenant-Id: west' "$base/orders/A1"
```

缺少支付键返回 400，金额不符返回 409。确认成功后，同租户、同一订单、同键同金额的重试返回首次确认时的 `paidTime` 和 `fulfillmentState=PENDING`。即使订单已经履约，这个回执也保持不变。换键重试返回 409，此时 GET 仍为 `FULFILLED`。履约后取消返回 409，其他租户查询返回 404。此处演示本地支付确认，没有调用外部支付渠道。

### 更多商品与订单操作

所有路径相对业务根路径，金额以整数分表示。目录管理按页读取当前状态，页号从 1 开始，每页及批量请求上限均为 100。

| 方法与路径 | 输入 | 预期 |
|---|---|---|
| `GET /goods?name=茶&page=1&size=10` | 商品名关键字可省略 | 返回 total、records、page、size |
| `GET /orders?state=CONFIRMED` | 状态可省略 | 订单按主键倒序，包含成交行 |
| `POST /goods/query/batch` | `["tea","coffee"]` | 按编码升序返回命中的商品 |
| `PUT /goods/tea` | `{"spuName":"新茶礼"}` | 改名，历史订单保持原名称 |
| `PUT /goods/tea/sale` | `{"onSale":false}` | 下架后下单返回 404，用 true 重新上架 |
| `POST /goods/tea/skus` | `{"skus":[{"skuCode":"gift","skuName":"礼盒","salePriceCent":3600}]}` | 同一租户的规格编码唯一，数据库冲突回滚整批 |
| `PUT /goods/tea/skus/prices` | `{"prices":{"tea-a":1250,"gift":3400}}` | 规格缺失返回 404，负数或小数返回 400，整批失败不改价 |
| `DELETE /goods/tea/skus/gift` | 无正文 | 移除最后一个规格返回 400 |
| `DELETE /goods/tea` | 无正文 | 商品及规格逻辑删除，保留业务编码和原有成交行 |
| `POST /orders/A1/cancel` | 无正文 | 待支付取消不退款，已付款未履约的正额订单取消进入 PROCESSING，重复取消不重复发事件 |

## 读写分离和状态历史

启动 `cqrs`，令 `base=http://127.0.0.1:8092/orders/trade`，复用上面的建档和下单请求。下列命令演示可见性边界。

```bash
trade_request "$base/orders/A1"
trade_request -X POST "$base/projections/orders/A1"
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a1' -d '{"paidAmountCent":2500}'
trade_request "$base/orders/A1"
trade_request "$base/orders/A1/history"
trade_request -X POST "$base/projections/orders/A1"
trade_request "$base/orders/A1"
```

首次查询尚未投影，返回 404。重建后查到 AWAITING_PAYMENT。支付完成时单笔查询仍为旧值，历史已包含版本 1 和 2，再次重建才读到 CONFIRMED。状态历史使用有长度前缀的租户和订单号构成流标识。只记录真实变更，业务数据、事件和下单 Outbox 在同一 JTA 事务中生效。订单表仍是写模型，版本历史只保存状态所需字段，不能据此重建所有订单明细。

## 两种真实会话

`satoken` 和 `shiro` 共用 `/orders/trade` 和 JSON 登录。默认包与同一模块的[轻量包](README.md#认证应用的两种构建方式)分开运行。启动前通过环境变量注入独立的 `TRADE_ALICE_KEY` 和 `TRADE_BOB_KEY`。缺少口令的账号关闭，两个口令相同时拒绝登录。不要把口令写入源码、命令参数或日志。自动验证脚本在内存中生成一次性值并在进程结束时释放。

| 后端 | 端口 | 请求头 | 接线 |
|---|---|---|---|
| Sa-Token | 8093 | `satoken` | [SaTokenMembers](ddd4j-quarkus-sample-satoken/src/main/java/io/ddd4j/quarkus/sample/satoken/SaTokenMembers.java) 提供角色和权限 |
| Shiro | 8094 | `X-Session-Id` | [ShiroRequestScope](ddd4j-quarkus-sample-shiro/src/main/java/io/ddd4j/quarkus/sample/shiro/ShiroRequestScope.java) 在请求期间绑定主体，通过 Subject.execute 恢复线程状态 |

1. 向 `POST /auth/login` 提交 JSON，字段为 `username` 和 `password`。从成功响应提取 `token`，按表中对应请求头发送。
2. 业务请求附带 `X-Tenant-Id: east`。alice 可以管理商品和订单，bob 只读。缺少登录态返回 401，越权或切换到 west 返回 403。
3. 调用 `POST /auth/logout` 传入会话头，返回 204。注销 alice 后，旧令牌失效，bob 仍能查询。可参考[进程验证脚本](scripts/verify-trade-runners.py)中的登录和登出请求。

要只验证其中一个认证后端，在仓库根目录执行下面的命令。脚本在本机生成独立口令，不要求事先启动服务。第一次启动完成交易，随后分别在缺少口令和两人共用口令的配置下重启，验证两人都无法换取会话。

```bash
python3 ddd4j-quarkus-samples/scripts/verify-trade-runners.py --host satoken
python3 ddd4j-quarkus-samples/scripts/verify-trade-runners.py --host shiro
```

## 验证与边界

```bash
./mvnw-quarkus -B -pl :ddd4j-quarkus-sample-panache -am -Ppanache-mysql test
```

可选 MySQL 测试需要 Docker。Quarkus Dev Services 启动专用 MySQL 8.4 测试库。保持数据库 URL、账号、口令等外部覆盖为空。测试通过 JDBC 元数据判断实际产品，并复用 [PanacheTradeTest](ddd4j-quarkus-sample-panache/src/test/java/io/ddd4j/quarkus/sample/panache/PanacheTradeTest.java) 的 HTTP、回滚、并发和 Outbox 断言。四个 Panache 宿主默认使用 H2。共享层的真实数据库测试另需 Docker。四个打包应用的进程测试还会先插入一款咖啡，再向茶礼批量添加新规格和已被咖啡占用的编码。收到 409 后重新读取茶礼，确认仍只有原规格，再单独提交新规格，验证可安全重试。

[OrderRollbackTest](ddd4j-quarkus-sample-cqrs/src/test/java/io/ddd4j/quarkus/sample/cqrs/OrderRollbackTest.java) 在消息落库后主动失败，核对交易、历史、Outbox 和提交后事件。当前下单只验证了本地可靠写入。Broker 投递、消费去重、死信恢复、跨实例投影、正式身份源、生产迁移和负载测试是独立验收项。示例只面向隔离环境。

## 逐层调试

从 [TradeResource](ddd4j-quarkus-sample-adapter-http/src/main/java/io/ddd4j/quarkus/sample/adapter/http/jaxrs/TradeResource.java) 的 `confirmPayment` 进入，跟到 [TradeService](ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/TradeService.java) 和 [TradeOrder](ddd4j-quarkus-sample-domain/src/main/java/io/ddd4j/quarkus/sample/domain/trade/model/TradeOrder.java) 的 `confirmPayment`、`paymentSnapshot`。比较首次支付、履约后的重放、换键拒绝三次请求，观察仓储是否产生新写入。再打开 [OrderRollbackTest](ddd4j-quarkus-sample-cqrs/src/test/java/io/ddd4j/quarkus/sample/cqrs/OrderRollbackTest.java)，在最终步骤失败时核对订单、历史和 Outbox。

认证宿主从服务端成员目录取得角色与权限，登录凭据仍由宿主配置提供。跟踪 [TradeMembers](ddd4j-quarkus-sample-auth-common/src/trade/java/io/ddd4j/quarkus/sample/auth/common/TradeMembers.java) 调用 [RbacService](ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/rbac/RbacService.java) 的角色解析和有效权限计算，可对比商户、只读成员和未登录请求。

## 对比五种持久化实现

要直接启动应用，先看 [MySQL 交易实战](STORES.md)。下列命令可单独验证各层。

在仓库根目录执行。前三种适配器各有独立的 Maven 测试类路径，使用 Testcontainers 启动一次性 MySQL。第四条在 bootstrap 中同时执行 MyBatis 交易流程和独立的 R2DBC 订阅测试。最后一条执行 Panache 的 Quarkus HTTP 测试。需要 Docker、可用的镜像和 Maven 仓库访问配置。

```bash
./mvnw-quarkus -B -pl :ddd4j-quarkus-sample-infrastructure-jpa -am verify -DskipTests=false
./mvnw-quarkus -B -pl :ddd4j-quarkus-sample-infrastructure-mybatis -am verify -DskipTests=false
./mvnw-quarkus -B -pl :ddd4j-quarkus-sample-infrastructure-mybatisplus -am verify -DskipTests=false
./mvnw-quarkus -B -pl :ddd4j-quarkus-sample-bootstrap -am verify -DskipTests=false
./mvnw-quarkus -B -pl :ddd4j-quarkus-sample-panache -am verify -DskipTests=false
```

- 同步实现共用 [TradePersistenceAssertions](ddd4j-quarkus-sample-testkit/src/main/java/io/ddd4j/quarkus/sample/testkit/TradePersistenceAssertions.java)。对照各模块的 `TradePersistenceTest`，检查跨事务读回、租户隔离、并发付款、商品维护、批量条件查询和支付快照。
- [TradeDatabase](ddd4j-quarkus-sample-infrastructure-common/src/main/java/io/ddd4j/quarkus/sample/infrastructure/TradeDatabase.java) 通过 ServiceLoader 选择一个同步实现。独立示例只引入 JPA、MyBatis 或 MyBatis-Plus 其中一个。初始化会执行建表逻辑，只能连接可销毁的测试库。四个原有 HTTP 宿主通过 CDI 装配 Panache，还需要 JTA、Outbox 和历史事件接线，不能仅替换 JDBC URL 来切换框架。
- [R2dbcTradeTest](ddd4j-quarkus-sample-bootstrap/src/test/java/io/ddd4j/quarkus/sample/R2dbcTradeTest.java) 直接装配响应式会话和用例。跟踪订阅、提交后事件、重复规格回滚、取消订阅和过期快照冲突。R2DBC 不参与同步 SPI 选择。

上游通用模块与本仓[模块表](README.md)一一对应，前缀改为 `ddd4j-quarkus-sample-`。保留原订单入口和测试，新增本仓共享的 HTTP 协议与持久化断言。前四个入口分别演示普通应用、CQRS、Sa-Token 和 Shiro，另外四个入口可直接比较持久化技术。

### 在调试器里切换同步仓储

可从 [TradeWorkflowTest](ddd4j-quarkus-sample-bootstrap/src/test/java/io/ddd4j/quarkus/sample/TradeWorkflowTest.java) 的 `startupAndRestartPreserveTenantScopedOrderSnapshots` 进入。测试使用 MyBatis。若在独立项目中切换，依赖 bootstrap 和一个同步实现，提供 MySQL Connector/J、专用测试数据源 `source` 和领域事件发布器 `publisher`。下面这段 JUnit 代码可以在同一份数据上先关掉服务再重新读取。

```java
String goods = """
        {"shopId":7,"spuName":"茶礼","skuCode":"tea-a","skuName":"单盒","salePriceCent":1250}
        """;
String order = """
        {"shopId":7,"items":[{"skuCode":"tea-a","quantity":2}]}
        """;
try (TradeApi api = TradeRuntime.start(source, publisher)) {
    assertEquals(201, api.createGoods("east", "tea", goods).getStatus());
    assertEquals(201, api.placeOrder("east", "A1", order).getStatus());
    assertEquals(409, api.createGoods("east", "other", goods).getStatus());
    assertEquals(404, api.goods("east", "other").getStatus());
}
try (TradeApi restarted = TradeRuntime.start(source, publisher)) {
    Reply saved = restarted.order("east", "A1");
    assertEquals(200, saved.getStatus());
    assertEquals(2500L, saved.getPayload().path("grossAmountCent").asLong());
    assertEquals(404, restarted.order("west", "A1").getStatus());
}
```

第二次建档使用另一商品编码和相同的规格编码。预期事务回滚，查不到 `other`。对照[交易表及租户唯一键](ddd4j-quarkus-sample-infrastructure-common/src/main/resources/db/trade/V1_0_0__trade.sql)和[首次支付回执列](ddd4j-quarkus-sample-infrastructure-common/src/main/resources/db/trade/V1_0_1__trade_order_payment_receipt.sql)可以定位约束来源。四个 HTTP 宿主由 Hibernate 建表，Panache 实体也声明了租户内的业务唯一键。

JPA、MyBatis、MyBatis-Plus 和 R2DBC 测试通过 [TradeMySql](ddd4j-quarkus-sample-testkit/src/main/java/io/ddd4j/quarkus/sample/testkit/TradeMySql.java) 分别创建 MySQL 8.0.36 容器。数据目录使用 768 MiB 上限的 tmpfs。连接或应用重建后可以重读，容器关闭后数据消失。测试不验证服务器崩溃后的磁盘恢复。
