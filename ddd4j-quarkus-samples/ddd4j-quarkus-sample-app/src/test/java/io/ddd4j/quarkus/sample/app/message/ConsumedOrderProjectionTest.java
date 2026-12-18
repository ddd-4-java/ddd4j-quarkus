package io.ddd4j.quarkus.sample.app.message;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConsumedOrderProjectionTest {
    @Test
    void repeatedDeliveryKeepsTheFirstCreation() {
        ConsumedOrderProjection projection = new ConsumedOrderProjection() { };
        OrderCreatedPayload first = mock(OrderCreatedPayload.class);
        OrderCreatedPayload retry = mock(OrderCreatedPayload.class);
        when(first.getOrderId()).thenReturn("O-17");
        when(retry.getOrderId()).thenReturn("O-17");
        projection.record(first);
        projection.record(retry);
        assertSame(first, projection.find("O-17").orElseThrow());
        projection.clear();
        assertTrue(projection.find("O-17").isEmpty());
    }
}
