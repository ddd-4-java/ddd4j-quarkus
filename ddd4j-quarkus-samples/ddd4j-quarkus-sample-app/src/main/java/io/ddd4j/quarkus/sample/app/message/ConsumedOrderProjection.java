package io.ddd4j.quarkus.sample.app.message;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 订单消费投影：保存真实 MQ listener 收到的订单，演示异步读模型。
 */
public abstract class ConsumedOrderProjection {

    /**
     * 无参构造函数。
     */
    public ConsumedOrderProjection() {
    }
    private final Map<String, OrderCreatedPayload> orders = new ConcurrentHashMap<>();

    /**
     * 按订单标识保留第一次消费结果，重复投递不会覆盖已经可见的创建信息。
     * @param event  事件
     */
    public void record(OrderCreatedPayload event) {
        orders.putIfAbsent(event.getOrderId(), event);
    }

    /**
     * 按订单 ID 查询消费结果。
     * @param orderId  订单标识
     * @return 方法返回结果
     */
    public Optional<OrderCreatedPayload> find(String orderId) {
        return Optional.ofNullable(orders.get(orderId));
    }

    /**
     * 清空演示投影，供重新演示与测试隔离使用。
     */
    public void clear() {
        orders.clear();
    }
}
