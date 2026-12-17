package io.ddd4j.quarkus.sample.layered;

import io.ddd4j.quarkus.sample.domain.order.event.OrderCreatedEvent;
import io.ddd4j.quarkus.sample.domain.order.model.aggregate.Order;
import io.ddd4j.quarkus.sample.domain.order.repository.OrderRepository;
import io.ddd4j.quarkus.sample.infrastructure.order.persistence.entity.OrderEntity;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.transaction.UserTransaction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 通过同一个业务端口检查真实事务边界，避免内存实现误通过。 */
@QuarkusTest
@TestProfile(PanacheOrderTest.Database.class)
class PanacheOrderTest {
    public static class Database implements QuarkusTestProfile {
        @Override
        public String getConfigProfile() {
            return "panache";
        }
    }

    @Singleton
    static class CreatedOrders {
        final List<Long> ids = new ArrayList<>();

        void record(@Observes OrderCreatedEvent event) {
            ids.add(event.getOrderId());
        }
    }

    @Inject
    CreatedOrders created;
    @Inject
    OrderRepository orders;
    @Inject
    UserTransaction transaction;

    @Test
    void shouldCommitAndRollbackWithPanache() throws Exception {
        Order saved = orders.save(Order.create("DB-1", "buyer", "张三"));
        assertEquals(saved.id(), orders.findByOrderNo("DB-1").orElseThrow().id());
        transaction.begin();
        try {
            orders.save(Order.create("DB-2", "buyer", "李四"));
            assertEquals(2L, OrderEntity.count());
        } finally {
            transaction.rollback();
        }
        assertTrue(orders.findByOrderNo("DB-2").isEmpty());
        assertEquals(1, orders.findByBuyerId("buyer").size());
        assertEquals(List.of(saved.id()), created.ids);
    }
}
