package io.ddd4j.sample.quarkus.mq.rabbitmq.mq;

import io.ddd4j.sample.quarkus.mq.rabbitmq.order.domain.event.OrderCreatedEvent;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 订单消费投影：保存真实 MQ listener 收到的订单，演示异步读模型。
 */
@ApplicationScoped
public class ConsumedOrderProjection {

    /** 构造 ConsumedOrderProjection 实例。 */
    public ConsumedOrderProjection() {
    }
    private final Map<String, OrderCreatedEvent> orders = new ConcurrentHashMap<>();

    /**
     * 由 MQ listener 记录已消费的订单事件。
     * @param event 消费到的订单创建事件
     */
    public void record(OrderCreatedEvent event) {
        orders.put(event.getOrderId(), event);
    }

    /**
     * 按订单 ID 查询消费结果。
     * @param orderId 订单标识
     * @return 匹配的订单创建事件，尚未消费时为空
     */
    public Optional<OrderCreatedEvent> find(String orderId) {
        return Optional.ofNullable(orders.get(orderId));
    }

    /**
     * 清空演示投影，供重新演示与测试隔离使用。
     */
    public void clear() {
        orders.clear();
    }
}
