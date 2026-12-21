package io.ddd4j.sample.quarkus.mq.kafka.order.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.ddd4j.mq.event.MQEvent;
import io.ddd4j.quarkus.sample.app.message.OrderCreatedPayload;
import lombok.Getter;

import java.util.Objects;

/**
 * 订单创建领域事件（MQ 事件）。
 *
 * <p>继承 {@link MQEvent}，与 Disruptor 示例完全一致，体现业务代码零 MQ 耦合。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 */
@Getter
public class OrderCreatedEvent extends MQEvent implements OrderCreatedPayload {

    private static final long serialVersionUID = 1L;

    /**
     * 订单标识。
     */
    private final String orderId;
    /**
     * 订单编号。
     */
    private final String orderNo;
    /**
     * 买家名称。
     */
    private final String buyerName;

    /**
     * 构造 OrderCreatedEvent 实例。
     * @param orderId  订单标识
     * @param orderNo  订单编号
     * @param buyerName  买家名称
     */
    @JsonCreator
    public OrderCreatedEvent(@JsonProperty("orderId") String orderId,
                             @JsonProperty("orderNo") String orderNo,
                             @JsonProperty("buyerName") String buyerName) {
        this.orderId = Objects.requireNonNull(orderId, "orderId");
        this.orderNo = Objects.requireNonNull(orderNo, "orderNo");
        this.buyerName = Objects.requireNonNull(buyerName, "buyerName");
        setTopic("ORDER");
        setTag("CREATED");
    }
}
