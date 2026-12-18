# 在 Quarkus 上用四种 MySQL 仓储跑同一笔交易

四个应用均提供 /api 下的 16 个商品和订单操作。可以用相同的业务请求对照各自的 SQL、事务和失败处理。已有的 [Panache、CQRS 和认证入口](README.md) 保持原端口。

## 先启动一个应用

在仓库根目录使用 JDK 21、仓库 Maven Wrapper、Python 3 和本机 Docker。Maven 需要已有的 DDD4J 3.0.x SNAPSHOT 仓库访问配置。首次运行需要取得 mysql:8.0.36 镜像。

```bash
store=jpa
./mvnw-quarkus -B -U -pl ":ddd4j-quarkus-sample-$store" -am verify -DskipTests=false
python3 -B ddd4j-quarkus-samples/scripts/trade_mysql.py "$store"
```

将 store 换成下面任意一项，构建和启动命令保持相同。各应用均有自己的 pom.xml、application.properties、REST 入口和 target/quarkus-app。发布目录须保留 fast-jar 的全部文件。

| store | 入口与默认 URL | 适合打断点的位置 |
|---|---|---|
| jpa | [JpaTradeResource](ddd4j-quarkus-sample-jpa/src/main/java/io/ddd4j/quarkus/sample/jpa/JpaTradeResource.java) · http://127.0.0.1:8095/api | [JpaTradeTransactions](ddd4j-quarkus-sample-jpa/src/main/java/io/ddd4j/quarkus/sample/jpa/JpaTradeTransactions.java) 开启 JTA，JpaTradeSession.inSession 使用当前事务的 EntityManager 绑定仓储 |
| mybatis | [MybatisTradeResource](ddd4j-quarkus-sample-mybatis/src/main/java/io/ddd4j/quarkus/sample/mybatis/MybatisTradeResource.java) · http://127.0.0.1:8096/api | [MybatisTradeSession](ddd4j-quarkus-sample-infrastructure-mybatis/src/main/java/io/ddd4j/quarkus/sample/infrastructure/mybatis/MybatisTradeSession.java) 为每笔交易创建会话，XML 中检查租户、门店和行锁 |
| mybatisplus | [MybatisPlusTradeResource](ddd4j-quarkus-sample-mybatisplus/src/main/java/io/ddd4j/quarkus/sample/mybatisplus/MybatisPlusTradeResource.java) · http://127.0.0.1:8097/api | [MybatisPlusTradeSession](ddd4j-quarkus-sample-infrastructure-mybatisplus/src/main/java/io/ddd4j/quarkus/sample/infrastructure/mybatisplus/MybatisPlusTradeSession.java) 装配拦截器、审计填充与 Mapper |
| r2dbc | [R2dbcTradeResource](ddd4j-quarkus-sample-r2dbc/src/main/java/io/ddd4j/quarkus/sample/r2dbc/R2dbcTradeResource.java) · http://127.0.0.1:8098/api | [R2dbcTradeSession](ddd4j-quarkus-sample-infrastructure-r2dbc/src/main/java/io/ddd4j/quarkus/sample/infrastructure/r2dbc/R2dbcTradeSession.java) 随订阅获取连接，用 Reactor Context 限定仓储作用域 |

[本地启动脚本](scripts/trade_mysql.py) 只启动所选的一个 Java 进程和一个临时数据库。它将 MySQL 端口随机绑定在回环地址，创建独立账号，待数据库可读后才运行应用。Ctrl+C 停止后临时库随容器释放。四个应用可以同时运行，数据彼此独立。它们用于本地业务演示，X-Tenant-Id 由调用者提供。需要登录和权限控制时请参考 [Sa-Token 与 Shiro](TRADE.md#两种真实会话)。

## 下单、重试和回滚

另开一个终端。按所选应用替换端口。

```bash
base=http://127.0.0.1:8095/api
trade_request() {
  curl -sS -w '\nHTTP %{http_code}\n' -H 'Content-Type: application/json' -H 'X-Tenant-Id: east' "$@"
}
trade_request -X POST "$base/goods/tea" -d '{"shopId":7,"spuName":"茶礼","skuCode":"tea-a","skuName":"单盒","salePriceCent":1250}'
trade_request -X POST "$base/orders/A1" -d '{"shopId":7,"items":[{"skuCode":"tea-a","quantity":2}]}'
trade_request -X PUT "$base/goods/tea/skus/prices" -d '{"prices":{"tea-a":950,"missing":1}}'
trade_request "$base/goods/tea"
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a' -d '{"paidAmountCent":2500}'
trade_request -X POST "$base/orders/A1/fulfill"
trade_request -X POST "$base/orders/A1/payment" -H 'Idempotency-Key: pay-a' -d '{"paidAmountCent":2500}'
trade_request "$base/orders/A1"
curl -i -H 'X-Tenant-Id: west' "$base/orders/A1"
```

商品、订单依次返回 201。调价中包含不存在的规格，整体返回 404。查询可见原价仍为 1250 分。支付返回 2500 分的首次回执。履约后重试返回相同支付时间和支付时的 PENDING 快照，直接读订单却能看到 FULFILLED。换租户读取返回 404。完整的 [商品、批量查询与订单管理请求](TRADE.md#更多商品与订单操作) 也可直接使用这里的 base。

## 直接运行 fast-jar

如果已经有专用、可销毁的 MySQL 8 实例和名为 ddd4j_trade 的空库，可以通过进程环境提供 TRADE_DB_PORT、TRADE_DB_USER、TRADE_DB_PASSWORD，TRADE_DB_HOST 默认是 127.0.0.1。用本地秘密管理器或 IDE 的私有运行配置注入账号与口令。不要把口令放进命令行或版本库。脚本模式已代办上述准备。

```bash
store=mybatisplus
java -jar "ddd4j-quarkus-samples/ddd4j-quarkus-sample-$store/target/quarkus-app/quarkus-run.jar"
```

同步入口启动时、响应式入口首次订阅时分别执行[四表初始化及支付回执迁移](ddd4j-quarkus-sample-infrastructure-common/src/main/resources/db/trade)。仅授予专用库的建表、迁移和读写权限。不要覆盖 Quarkus 数据源或指向任何业务库。直接运行时数据库由调用者维护，重启应用可以重读原订单。

## 比较事务和实际制品

```mermaid
flowchart TD
    A[请求与租户] --> B{当前应用}
    B -->|JPA| C[工作线程与 JTA]
    B -->|MyBatis 或 MyBatis-Plus| D[工作线程与 SqlSession]
    B -->|R2DBC| E[Uni 订阅与响应式连接]
    C --> F[锁定聚合并处理商品和订单]
    D --> F
    E --> F
    F -->|成功| G[提交并发布本地领域事件]
    F -->|异常| H[回滚并释放仓储范围]
    E -->|事务中取消| H
```

Quarkus 负责 JPA 实体增强与事务上下文。两个 MyBatis 入口从 ServiceLoader 选择对应的唯一实现，关闭未提交的会话会回滚。R2DBC 把 Reactor 发布者转换为 Quarkus REST 的 Uni，保留异步结果和取消通路。四个 MySQL 入口都演示本地领域事件。Outbox、事件历史和读侧显式重建由已有的 Panache 与 CQRS 应用演示。

```bash
./mvnw-quarkus -B -pl :ddd4j-quarkus-sample-jpa,:ddd4j-quarkus-sample-mybatis,:ddd4j-quarkus-sample-mybatisplus,:ddd4j-quarkus-sample-r2dbc -am verify -DskipTests=false
for store in jpa mybatis mybatisplus r2dbc; do
  python3 -B ddd4j-quarkus-samples/scripts/verify-trade-runners.py --host "$store" || exit 1
done
```

[宿主测试](ddd4j-quarkus-sample-testkit/src/main/java/io/ddd4j/quarkus/sample/testkit/TradeJourney.java) 覆盖租户、快照、规格增删、支付和取消。[进程验收](scripts/verify-trade-runners.py) 还检查最终打包的仓储依赖，对同一数据库先后启动两次 Java 进程，确认订单和租户边界在应用重启后仍然有效。这个检查仅验证应用重启，数据库本身保持运行。
