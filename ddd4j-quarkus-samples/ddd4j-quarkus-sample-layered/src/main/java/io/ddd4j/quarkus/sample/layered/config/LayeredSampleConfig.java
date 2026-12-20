package io.ddd4j.quarkus.sample.layered.config;

import io.ddd4j.quarkus.sample.domain.order.model.aggregate.Order;
import io.ddd4j.quarkus.sample.domain.order.repository.OrderRepository;
import io.ddd4j.quarkus.sample.infrastructure.order.persistence.OrderRepositoryImpl;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** 两种运行方式对应用层只暴露一个订单仓储。 */
@ApplicationScoped
public class LayeredSampleConfig {

    /** 创建订单装配组件。 */
    public LayeredSampleConfig() {
    }

    /**
     * 根据持久化单元的运行状态选择订单仓储。
     *
     * @param active 当前持久化单元是否启用
     * @param database CDI 管理的事务仓储代理
     * @return 当前模式的订单仓储
     */
    @Produces
    @Singleton
    public OrderRepository orderRepository(
            @ConfigProperty(name = "quarkus.hibernate-orm.active") boolean active,
            OrderRepositoryImpl database) {
        return active ? database : new InMemoryOrderRepository();
    }

    /**
     * 内存版订单仓储：仅用于分层示例演示。
     *
     * <p>使用 {@link ConcurrentHashMap} 保证多线程安全；实现 {@code findAll()}
     * 供应用层 {@code pageOrders} 做内存过滤分页（生产环境由数据库下推）。</p>
     */
    static final class InMemoryOrderRepository implements OrderRepository {

        private final Map<Long, Order> storage = new ConcurrentHashMap<>();
        private final AtomicLong idGenerator = new AtomicLong(1L);

        @Override
        public Optional<Order> findById(Long id) {
            return Optional.ofNullable(storage.get(id));
        }

        @Override
        public Optional<Order> findByOrderNo(String orderNo) {
            return storage.values().stream()
                    .filter(order -> orderNo.equals(order.getOrderNo()))
                    .findFirst();
        }

        @Override
        public List<Order> findByBuyerId(String buyerId) {
            return storage.values().stream()
                    .filter(order -> buyerId.equals(order.getBuyerId()))
                    .toList();
        }

        @Override
        public Order save(Order aggregate) {
            Objects.requireNonNull(aggregate, "aggregate must not be null");
            if (Objects.isNull(aggregate.id())) {
                // 新增：回填主键（与基础设施层 Panache 实现语义一致）
                aggregate.setId(idGenerator.getAndIncrement());
            }
            storage.put(aggregate.id(), aggregate);
            return aggregate;
        }

        @Override
        public List<Order> findAll() {
            return List.copyOf(storage.values());
        }
    }
}
