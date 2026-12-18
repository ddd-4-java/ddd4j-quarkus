# 分层订单与消息实战

使用 JDK 21，在仓库根目录执行命令。每个应用生成自己的 `target/quarkus-app/quarkus-run.jar`，运行时需保留整个 `quarkus-app` 目录。启动脚本使用 Python 3 标准库。分层订单和 Disruptor 无需外部服务。Kafka、RabbitMQ 可以连接专用测试环境，也可以由脚本启动临时 Docker 容器。

## 构建

```bash
./mvnw-quarkus -B -ntp -pl :ddd4j-quarkus-sample-layered,:ddd4j-quarkus-sample-mq-disruptor,:ddd4j-quarkus-sample-mq-kafka,:ddd4j-quarkus-sample-mq-rabbitmq -am clean verify -DskipTests=false
```

构建包含真实 Broker 集成测试，需要 Docker。只构建分层订单可将 `-pl` 后的模块列表换成 `:ddd4j-quarkus-sample-layered`。以下应用默认分别监听 `127.0.0.1:8080`，请选择一个启动。在另一个终端执行请求。按 Ctrl+C 结束应用，脚本会关闭自己创建的临时 Broker。需要并行调试时，在命令前加 `QUARKUS_HTTP_PORT=8081` 并相应调整客户端地址。

## 分层订单

```bash
# 内存仓储
python3 -B ddd4j-quarkus-samples/scripts/order_apps.py layered

# 或者使用同一运行包的 panache 配置，启用 H2 和 JTA
python3 -B ddd4j-quarkus-samples/scripts/order_apps.py layered-panache
```

直接运行 H2 模式的等价命令为 `java -Dquarkus.profile=panache -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered/target/quarkus-app/quarkus-run.jar`。两种模式都仅在本进程保留数据。H2 适合检查事务提交和回滚，重启后重新建表。

```bash
base=http://127.0.0.1:8080
curl -fsS "$base/hello"
id=$(curl -fsS -H 'Content-Type: application/json' -d '{"orderNo":"L-17","buyerId":"buyer-17","buyerName":"示例买家"}' "$base/api/orders" |
  python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["id"])')
curl -fsS "$base/api/orders/$id"
curl -fsS -X POST "$base/api/orders/$id/pay"
curl -fsS -X POST "$base/api/orders/$id/ship"
curl -fsS "$base/api/orders?buyerId=buyer-17&page=1&size=10"
curl -i -X POST "$base/api/orders/$id/cancel"
```

首次调用返回 `ddd4j-quarkus`。状态依次为 CREATED、PAID、SHIPPED。发货后取消返回 409，查询不存在的订单返回 400。H2 模式的业务单号唯一，重复演示请换单号。

[LayeredSampleConfig](ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/layered/config/LayeredSampleConfig.java) 选择仓储。跟随 [OrderResource](ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/adapter/web/OrderResource.java) 进入应用服务、订单聚合和 [Panache 仓储](ddd4j-quarkus-sample-layered/src/main/java/io/ddd4j/quarkus/sample/infrastructure/order/persistence/OrderRepositoryImpl.java)。数据库提交成功后才发布进程内事件。此回调不承诺崩溃恢复，需要可靠投递时参考 [交易示例的 Outbox](TRADE.md)。

## 三种消息应用

```bash
python3 -B ddd4j-quarkus-samples/scripts/order_apps.py mq-disruptor
python3 -B ddd4j-quarkus-samples/scripts/order_apps.py mq-kafka --temporary-broker
python3 -B ddd4j-quarkus-samples/scripts/order_apps.py mq-rabbitmq --temporary-broker
```

每次选择一条命令。临时 Kafka 使用单节点 KRaft，临时 RabbitMQ 使用随机口令。脚本只发布回环地址上的端口，不挂载业务目录。连接已有专用测试 Broker 时去掉 `--temporary-broker`。Kafka 通过 `DDD4J_MQ_KAFKA_BOOTSTRAP_SERVERS` 配置。RabbitMQ 通过 `DDD4J_MQ_RABBIT_HOST`、`DDD4J_MQ_RABBIT_PORT`、`DDD4J_MQ_RABBIT_VHOST`、`DDD4J_MQ_RABBIT_USERNAME`、`DDD4J_MQ_RABBIT_PASSWORD` 配置，请从安全环境注入凭据。避免与业务消费组或队列混用。

```bash
base=http://127.0.0.1:8080
id=$(curl -fsS -H 'Content-Type: application/json' -d '{"orderNo":"MQ-17","buyerId":"buyer-17","buyerName":"示例买家"}' "$base/orders" |
  python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')
curl -i "$base/orders/$id/projection"
curl -i -H 'Content-Type: application/json' -d '{}' "$base/orders"
```

创建接口返回 UUID 和 CREATED 状态。监听器尚未收到此消息或 ID 不存在时，投影接口返回 404，可稍后再次查询。消费成功返回 200，核对 orderId、orderNo、buyerName、topic 及 tag。最后一条缺少订单号的请求应返回 400。

| 应用 | 传输 | 主题 | 标签 |
|---|---|---|---|
| mq-disruptor | 进程内 | ORDER | CREATED |
| mq-kafka | Kafka | ORDER | CREATED |
| mq-rabbitmq | RabbitMQ Topic Exchange | ORDER | created |

[共享下单用例](ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/message/MessageOrderService.java) 使用各宿主的原始事件类型。RabbitMQ 先保存内存订单。只有监听器会更新[消费投影](ddd4j-quarkus-sample-app/src/main/java/io/ddd4j/quarkus/sample/app/message/ConsumedOrderProjection.java)。以订单 ID 去重，重启后清空。重复 POST 会创建新的订单。此示例不保证发送与本地保存的原子性，HTTP 成功不能证明异步消费成功。

## 验收与迁移

```bash
python3 -B ddd4j-quarkus-samples/scripts/verify-order-runners.py
python3 -B ddd4j-quarkus-samples/scripts/verify-order-runners.py --host mq-kafka
```

第一条命令启动五种运行方式，自动分配测试端口，并验证实际响应和消息消费。第二条命令只验证 Kafka。验证脚本不会连接用户配置的外部 Broker。

迁移时把旧模块后缀 api、adapter、infrastructure 的应用依赖和启动路径指向 layered，common 的响应类型和常量改由 client 提供。保留原 Java 包及订单 HTTP 路由。交易应用继续使用 adapter-http 和各自的基础设施，认证应用仍有独立的 lite 与 trade 包。
