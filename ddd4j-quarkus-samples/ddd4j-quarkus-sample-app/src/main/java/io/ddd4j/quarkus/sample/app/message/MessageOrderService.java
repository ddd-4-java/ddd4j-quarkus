package io.ddd4j.quarkus.sample.app.message;

import io.ddd4j.mq.event.MQEvent;
import io.ddd4j.quarkus.sample.client.order.OrderClientService.CreateOrderRequest;
import io.ddd4j.quarkus.sample.domain.message.Order;

import java.util.Objects;
import java.util.function.Function;

/** 创建订单并通过宿主提供的消息工厂发布原始类型的事件。 */
public final class MessageOrderService {
    private final Function<Order, MQEvent> events;

    /**
     * 绑定宿主的订单消息工厂。
     *
     * @param events 创建与订阅者匹配的事件
     */
    public MessageOrderService(Function<Order, MQEvent> events) {
        this.events = Objects.requireNonNull(events);
    }

    /**
     * 校验请求并创建订单。
     *
     * @param request 订单参数
     * @return 已发布创建事件的订单
     */
    public Order create(CreateOrderRequest request) {
        if (Objects.isNull(request) || Objects.isNull(request.orderNo())) {
            throw new IllegalArgumentException("orderNo must not be null");
        }
        if (Objects.isNull(request.buyerId()) || Objects.isNull(request.buyerName())) {
            throw new IllegalArgumentException("buyerId and buyerName must not be null");
        }
        Order order = Order.create(request.orderNo(), request.buyerId(), request.buyerName());
        events.apply(order).publish();
        return order;
    }
}
