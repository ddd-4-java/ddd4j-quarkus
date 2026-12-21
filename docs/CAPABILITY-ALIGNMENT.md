# DDD4J Quarkus 维护线对照

| 维护线 | Java | Maven | DDD4J | JSON |
|---|---|---|---|---|
| `feature/3.3.x` | 17 编译，17 和 21 验证 | `./mvnw` 3.9.16 | 2.0.x | Jackson 2 |
| `master`、`feature/4.0.x` | 21 | `./mvnw-quarkus` 4.0.0-rc-6 | 3.0.x | 消息用 Jackson 3，REST 用 Jackson 2 |

两条线沿用 Quarkus 3.40.2.1。[双模型校验](../ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py) 先验证原始平台，再验证仅将 Connector/J 固定为 26.10.0 的构建。安全扫描要求运行时和构建测试清单都只有这一个驱动，且实际 JAR 的摘要一致。

## 如何验证行为

| 范围 | 入口和预期 |
|---|---|
| [26 个示例模块](../ddd4j-quarkus-samples/README.md) | 13 个可独立打包的应用，另有 13 个共享模块。启动分层订单的内存和 Panache 模式，再运行 Disruptor、Kafka、RabbitMQ 三个消息应用。 |
| [商品交易](../ddd4j-quarkus-samples/TRADE.md) | 运行 Panache、CQRS、Sa-Token、Shiro 及四种 MySQL 宿主，验证成交价、支付重试、事务回滚和重启后查询。 |
| [认证](../ddd4j-quarkus-auth) | 原生 JWT、Sa-Token、Shiro 均验证轻量与交易模式。检查会话隔离、撤销、未知账号、租户隔离和 Redis 后端。 |
| [CI](../.github/workflows/ci.yml) | 核对具名测试结果、零跳过、运行包、消息适配器和日志。测试中的本地 ONS 与 TDMQ 端点不验证云服务凭据。 |
| [文件上传](../ddd4j-quarkus-extensions/ddd4j-quarkus-extension-validation) | 3.3.x 保留原 `validate` 和旧检查器，Easy4J 策略使用 `validateUpload`。4.0.x 的 `validate` 直接接收 Easy4J 策略。跨版本代码统一用 `validateUpload`。 |

详见[本次验收范围](superpowers/specs/2026-12-20-maintenance-parity.md)。

当前行为见[兼容约定与门禁](MAINTENANCE-PARITY.md)。[早期验证记录](CAPABILITY-HISTORY.md)保留当时的测试数量和限制。
