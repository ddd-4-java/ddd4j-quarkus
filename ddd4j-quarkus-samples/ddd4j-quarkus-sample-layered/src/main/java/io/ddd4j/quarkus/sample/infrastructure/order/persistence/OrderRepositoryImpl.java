package io.ddd4j.quarkus.sample.infrastructure.order.persistence;

import io.ddd4j.core.ddd.event.DomainEvent;
import io.ddd4j.quarkus.sample.domain.order.event.OrderCreatedEvent;
import io.ddd4j.quarkus.sample.domain.order.model.OrderStatus;
import io.ddd4j.quarkus.sample.domain.order.model.aggregate.Order;
import io.ddd4j.quarkus.sample.domain.order.repository.OrderRepository;
import io.ddd4j.quarkus.sample.infrastructure.order.persistence.entity.OrderEntity;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Panache 仓储。外层事务回滚时不发布订单事件。 */
@ApplicationScoped
@Typed(OrderRepositoryImpl.class)
@Transactional
public class OrderRepositoryImpl implements OrderRepository {

    /**
     * 无参构造函数。
     */
    public OrderRepositoryImpl() {
    }

    @Override
    public Order save(Order aggregate) {
        if (Objects.isNull(aggregate.id())) {
            // 新增：插入实体后回填主键
            OrderEntity entity = toEntity(aggregate);
            OrderEntity.persist(entity);
            aggregate.setId(entity.id);
        } else {
            // 更新：复制字段到托管实体，Panache 脏检查在事务提交时自动 flush
            Optional<OrderEntity> optional = OrderEntity.findByIdOptional(aggregate.id());
            OrderEntity entity = optional.orElseThrow(
                    () -> new IllegalArgumentException("Order not found: " + aggregate.id()));
            copyTo(entity, aggregate);
            entity.persist();
        }
        // 持久化成功后发布领域事件
        publishEvents(aggregate);
        return aggregate;
    }

    @Override
    public Optional<Order> findById(Long id) {
        Optional<OrderEntity> optional = OrderEntity.findByIdOptional(id);
        return optional.map(this::toDomain);
    }

    @Override
    public Optional<Order> findByOrderNo(String orderNo) {
        PanacheQuery<OrderEntity> query = OrderEntity.find("orderNo", orderNo);
        Optional<OrderEntity> optional = query.firstResultOptional();
        return optional.map(this::toDomain);
    }

    @Override
    public List<Order> findByBuyerId(String buyerId) {
        List<OrderEntity> entities = OrderEntity.list("buyerId", buyerId);
        return entities.stream().map(this::toDomain).toList();
    }

    @Override
    public List<Order> findAll() {
        List<OrderEntity> entities = OrderEntity.listAll();
        return entities.stream().map(this::toDomain).toList();
    }

    @Override
    public void deleteById(Long id) {
        OrderEntity.deleteById(id);
    }

    @Inject
    Event<PendingOrderEvent> pending;

    // 使用单独的提交信号，避免框架发布的 DomainEvent 再次触发本观察器。
    static final class PendingOrderEvent {
        private final DomainEvent<?> event;

        PendingOrderEvent(DomainEvent<?> event) {
            this.event = event;
        }
    }

    private void publishEvents(Order aggregate) {
        for (DomainEvent<?> event : aggregate.pullDomainEvents()) {
            if (event instanceof OrderCreatedEvent created && Objects.isNull(created.getOrderId())) {
                event = new OrderCreatedEvent(aggregate.id(), aggregate.getOrderNo(), aggregate.getBuyerId(),
                        aggregate.getBuyerName(), aggregate.getTotalAmount());
            }
            pending.fire(new PendingOrderEvent(event));
        }
    }

    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    void publishCommitted(@Observes(during = TransactionPhase.AFTER_SUCCESS) PendingOrderEvent committed) {
        committed.event.publish();
    }

    private OrderEntity toEntity(Order aggregate) {
        OrderEntity entity = new OrderEntity();
        copyTo(entity, aggregate);
        return entity;
    }

    /**
     * 聚合根 → 托管实体（更新场景，逐字段拷贝）。
     */
    private void copyTo(OrderEntity entity, Order aggregate) {
        entity.orderNo = aggregate.getOrderNo();
        entity.buyerId = aggregate.getBuyerId();
        entity.buyerName = aggregate.getBuyerName();
        entity.status = aggregate.getStatus().getCode();
        entity.totalAmount = aggregate.getTotalAmount();
        entity.createdTime = aggregate.getCreatedTime();
    }

    /**
     * 持久化实体 → 聚合根（通过默认构造器 + setter 还原，不触发创建事件）。
     */
    private Order toDomain(OrderEntity entity) {
        Order order = new Order();
        order.setId(entity.id);
        order.setOrderNo(entity.orderNo);
        order.setBuyerId(entity.buyerId);
        order.setBuyerName(entity.buyerName);
        order.setStatus(OrderStatus.fromCode(entity.status));
        order.setTotalAmount(entity.totalAmount);
        order.setCreatedTime(entity.createdTime);
        return order;
    }
}
