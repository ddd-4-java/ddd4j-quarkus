package io.ddd4j.sample.quarkus.mq.rabbitmq.order.web;

import io.ddd4j.quarkus.sample.adapter.http.jaxrs.MessageOrderResource;
import io.ddd4j.quarkus.sample.app.message.ConsumedOrderProjection;
import io.ddd4j.quarkus.sample.app.message.MessageOrderService;
import io.ddd4j.sample.quarkus.mq.rabbitmq.order.domain.event.OrderCreatedEvent;
import io.ddd4j.sample.quarkus.mq.rabbitmq.order.infrastructure.InMemoryOrderRepository;
import jakarta.inject.Inject;
import jakarta.ws.rs.Path;

/** 绑定本应用的订单事件类型与消费者。 */
@Path("/orders")
public class OrderResource extends MessageOrderResource {
    /**
     * 将当前应用的消息类型绑定到共享下单流程。
     *
     * @param projection 监听器维护的订单投影
     * @param repository RabbitMQ 示例的订单存储
     */
    @Inject
    public OrderResource(ConsumedOrderProjection projection, InMemoryOrderRepository repository) {
        super(new MessageOrderService(order -> {
            repository.save(order);
            return new OrderCreatedEvent(order.getId(), order.getOrderNo(), order.getBuyerName());
        }), projection);
    }
}
