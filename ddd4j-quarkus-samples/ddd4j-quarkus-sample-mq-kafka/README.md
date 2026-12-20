# ddd4j-quarkus-sample-mq-kafka

Kafka 订单示例：`POST /orders` 创建订单，应用服务调用
`OrderCreatedEvent.publish()`，框架注册的 `@MQEventListener` 消费后更新
`ConsumedOrderProjection`。投影使用应用级内存状态，仅用于演示异步消费结果，
重启后丢失。

## 创建订单与查询投影

```bash
curl -fsS -X POST http://127.0.0.1:8080/orders \
  -H 'Content-Type: application/json' \
  -d '{"orderNo":"ORD-001","buyerId":"B001","buyerName":"张三"}'
```

记下返回的 `id`，用 `GET /orders/{id}/projection` 查询消费结果。监听器收到消息前可能返回 404，稍后重试。消费成功后核对订单 ID、编号、买家名称、topic 和 tag。重复提交订单会生成新的 ID。

## 配置与运行

依赖 `io.ddd4j.quarkus:ddd4j-quarkus-mq-kafka`，通过显式依赖索引发现
框架 CDI 生产者，保留 listener，并由框架启动注册器初始化真实客户端。
连接已有的专用测试 Kafka 时，可通过 `DDD4J_MQ_KAFKA_BOOTSTRAP_SERVERS` 指定地址。
`KafkaMqConfig` 将连接地址及消费者组绑定到实际客户端。

在仓库根目录使用 JDK 21、Python 3 和仓库的 Maven Wrapper。请先启动 Docker。验证使用临时容器，运行命令中的 `--temporary-broker` 会单独启动测试用 Kafka。连接已有的专用测试环境时去掉该参数。上游依赖的准备方式见[项目说明](../../README.md#contributing)。

```bash
./mvnw-quarkus -B -U -pl :ddd4j-quarkus-sample-mq-kafka -am clean verify -DskipTests=false
python3 -B ddd4j-quarkus-samples/scripts/order_apps.py mq-kafka --temporary-broker
```

应用监听 `http://127.0.0.1:8080`。打开另一个终端发送上面的 HTTP 请求。这个模块独立打包，运行入口是 `target/quarkus-app/quarkus-run.jar`，复制应用时需要保留整个 `quarkus-app` 目录。

## 端到端测试

上面的 `clean verify` 会执行测试。还可以用以下命令单独启动并验证已打包的应用，自动检查下单和消费投影。操作细节见[分层订单与消息实战](../ORDERS.md#三种消息应用)。

```bash
python3 -B ddd4j-quarkus-samples/scripts/verify-order-runners.py --host mq-kafka
```

需要可用的 Docker。测试通过薄生命周期适配器复用共享
`KafkaQuarkusTestResource`，由夹具启动容器并注入动态端口；
测试不复制容器实现，也不手动注册或调用 listener。
每次测试清空消费投影，发送唯一订单，最多等待 30 秒断言异步消费结果。
