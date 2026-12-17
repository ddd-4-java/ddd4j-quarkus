package io.ddd4j.sample.quarkus.mq.kafka.mq;

import io.ddd4j.mq.annotation.MQEventListener;
import io.ddd4j.sample.quarkus.mq.kafka.order.domain.OrderCreatedEvent;
import jakarta.enterprise.context.ApplicationScoped;
import io.ddd4j.quarkus.sample.app.message.ConsumedOrderProjection;
import io.quarkus.arc.Unremovable;
import lombok.extern.slf4j.Slf4j;

/**
 * 订单创建事件 Kafka MQ 消费者。
 *
 * <p>使用 {@link MQEventListener} 声明订阅关系，与 Disruptor 示例的监听器代码完全一致。
 * 切换 MQ 时本类无需修改。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 */
@Slf4j
@ApplicationScoped
@Unremovable
public class OrderCreatedMqListener extends ConsumedOrderProjection {

    /**
     * 无参构造函数。
     */
    public OrderCreatedMqListener() {
    }

    /**
     * 处理 OrderCreatedEvent（从 Kafka Topic 消费）。
     *
     * @param event 订单创建事件
     */
    @MQEventListener(topic = "ORDER", tags = "CREATED")
    public void onOrderCreated(OrderCreatedEvent event) {
        record(event);
        log.info("已消费订单 {}，主题 {}，标签 {}", event.getOrderId(), event.getTopic(), event.getTag());
    }
}
