package io.ddd4j.quarkus.sample.cqrs;

import io.ddd4j.core.ddd.event.DomainEventPublisher;
import io.ddd4j.data.mq.store.panache.PanacheMQOutboxStore;
import io.ddd4j.mq.integration.OutboxIntegrationEventWriter;
import io.ddd4j.mq.integration.ReliableEventWriter;
import io.ddd4j.quarkus.sample.app.TradeService;
import io.ddd4j.quarkus.sample.app.integration.TradeOrderIntegrationEventMapper;
import io.ddd4j.quarkus.sample.testkit.TradeJourney;
import io.ddd4j.quarkus.sample.client.command.PlaceTradeOrderCmd;
import io.ddd4j.quarkus.sample.client.command.TradeOrderItemCmd;
import io.ddd4j.quarkus.sample.domain.trade.event.TradeOrderPlaced;
import io.ddd4j.quarkus.sample.domain.trade.repository.TradeSession;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 在写完真实 Outbox 后引发异常，验证业务、历史、消息一起回滚，提交后的观察者没有收到通知。 */
@QuarkusTest
class OrderRollbackTest {

    private static final AtomicInteger PUBLISHED = new AtomicInteger();

    @Inject
    TradeSession.Transactions transactions;

    @Inject
    DomainEventPublisher events;

    @Inject
    PanacheMQOutboxStore outbox;

    @Inject
    EntityManager manager;

    void placed(@Observes TradeOrderPlaced event) {
        if ("abort".equals(event.getTenantId())) {
            PUBLISHED.incrementAndGet();
        }
    }

    @Test
    void shouldRollbackOrderHistoryAndOutboxWhenFinalStepFails() {
        TradeJourney api = new TradeJourney("/orders/trade", Map.of());
        api.request("abort").body(TradeJourney.GOODS).post("/goods/tea").then().statusCode(201);
        JsonMapper json = JsonMapper.builder().findAndAddModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
        ReliableEventWriter writer = new OutboxIntegrationEventWriter(outbox, json);
        ReliableEventWriter failing = (event, destination, at) -> {
            writer.append(event, destination, at);
            manager.flush();
            throw new IllegalStateException("模拟提交前失败");
        };
        TradeService service = new TradeService(transactions, events, Clock.systemUTC(), failing,
                new TradeOrderIntegrationEventMapper(json), "trade.orders");
        TradeOrderItemCmd item = new TradeOrderItemCmd();
        item.setSkuCode("tea-a");
        item.setQuantity(2L);
        PlaceTradeOrderCmd order = new PlaceTradeOrderCmd();
        order.setTenantId("abort");
        order.setOrderNo("A1");
        order.setShopId(7L);
        order.setItems(List.of(item));
        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> service.place(order));
        assertEquals("模拟提交前失败", failure.getMessage());
        assertEquals(0, PUBLISHED.get());
        api.request("abort").post("/projections/orders/A1").then().statusCode(404);
        api.request("abort").get("/orders/A1/history").then().statusCode(404);
        transactions.execute("abort", session -> {
            assertEquals(0L, manager.createQuery(
                    "select count(o) from OutboxRecordEntity o where o.tenantId = 'abort'", Long.class).getSingleResult());
            return null;
        });
        api.request("abort").body(TradeJourney.ORDER).post("/orders/A1").then().statusCode(201);
        assertEquals(1, PUBLISHED.get());
    }
}
