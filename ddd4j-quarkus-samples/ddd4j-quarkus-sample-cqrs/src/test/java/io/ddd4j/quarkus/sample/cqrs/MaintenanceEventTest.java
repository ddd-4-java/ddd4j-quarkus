package io.ddd4j.quarkus.sample.cqrs;

import io.ddd4j.core.cqrs.eventstore.StoredAggregateId;
import io.ddd4j.core.cqrs.eventstore.jackson.EventPayloadSerializer;
import io.ddd4j.mq.integration.IntegrationEventEnvelope;
import io.ddd4j.quarkus.sample.app.integration.TradeOrderIntegrationEventMapper;
import io.ddd4j.quarkus.sample.domain.goods.model.GoodsSkuOffer;
import io.ddd4j.quarkus.sample.domain.trade.event.TradeOrderPlaced;
import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrder;
import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrderItem;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 写出本线真实事件，同时读取另一维护线生成的协议样本。 */
class MaintenanceEventTest {
    @Test
    void exchangeOutboxAndReplayHistory() throws Exception {
        TradeOrderItem item = TradeOrderItem.fromOffer("T", 1, new GoodsSkuOffer(7L, "茶", "一盒", 1200L), 2L);
        TradeOrder order = TradeOrder.place("T", "O", 3L, List.of(item));
        JsonMapper json = JsonMapper.builder().findAndAddModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
        IntegrationEventEnvelope placed = new TradeOrderIntegrationEventMapper(json).map(new TradeOrderPlaced(order));
        TradeOrder paid = order.confirmPayment(2400, LocalDateTime.of(2026, 12, 15, 9, 0));
        EventPayloadSerializer history = new OrderHistory().serializer();
        OrderHistory.OrderStateChanged change = new OrderHistory.OrderStateChanged(
                new StoredAggregateId("TradeOrder:1:TO"), paid);
        Path output = Files.createDirectories(Path.of("target", "wire"));
        String wire = json.writeValueAsString(placed);
        Files.writeString(output.resolve("placed.json"), wire);
        Files.writeString(output.resolve("paid.json"), history.serialize(change));
        IntegrationEventEnvelope roundTrip = json.readValue(wire, IntegrationEventEnvelope.class);
        assertEquals(json.readTree(wire), json.readTree(json.writeValueAsString(roundTrip)));
        assertTrue(json.readTree(wire).get("occurredAt").isTextual());
        Path input = Path.of(System.getProperty("parity.events", "src/test/resources/peer"));
        String message = Files.readString(input.resolve("placed.json"));
        IntegrationEventEnvelope received = json.readValue(message, IntegrationEventEnvelope.class);
        assertEquals("trade.order-placed", received.eventType());
        assertEquals(1, received.schemaVersion());
        assertEquals("TradeOrder", received.aggregateType());
        assertEquals("O", received.aggregateId());
        assertEquals("T", received.tenantId());
        assertEquals(json.readTree(wire).get("payload"), received.payload());
        assertEquals(2400L, received.payload().get("grossAmountCent").longValue());
        assertEquals(1, received.payload().get("itemCount").intValue());
        assertEquals(json.readTree(message).get("eventId").asText(), received.eventId());
        assertEquals(received.occurredAt(), java.time.Instant.parse(json.readTree(message).get("occurredAt").asText()));
        assertThrows(com.fasterxml.jackson.core.JsonProcessingException.class, () -> json.readValue("{}", IntegrationEventEnvelope.class));
        String stored = Files.readString(input.resolve("paid.json"));
        OrderHistory.OrderStateChanged restored = (OrderHistory.OrderStateChanged) history.deserialize(
                stored, OrderHistory.OrderStateChanged.class);
        assertEquals(change.getOrderState(), restored.getOrderState());
        assertEquals(change.getFulfillmentState(), restored.getFulfillmentState());
        assertEquals(change.getRefundState(), restored.getRefundState());
        assertEquals(2400L, restored.getPaidAmountCent());
        assertThrows(IllegalStateException.class, () -> history.deserialize("{", OrderHistory.OrderStateChanged.class));
    }
}
