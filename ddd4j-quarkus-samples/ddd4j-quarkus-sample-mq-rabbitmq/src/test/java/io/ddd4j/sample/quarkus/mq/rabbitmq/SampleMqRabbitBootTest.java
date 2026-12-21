package io.ddd4j.sample.quarkus.mq.rabbitmq;

import io.ddd4j.sample.quarkus.mq.rabbitmq.order.domain.event.OrderCreatedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import io.ddd4j.quarkus.sample.app.message.ConsumedOrderProjection;
import io.ddd4j.quarkus.sample.app.message.OrderCreatedPayload;
import io.restassured.path.json.JsonPath;
import java.util.Optional;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import io.ddd4j.quarkus.mq.testcontainers.RabbitMqQuarkusTestResource;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * 验证 HTTP 创建订单经真实 MQ 消费后产生相同订单的投影。
 */
@QuarkusTest
@QuarkusTestResource(SampleMqRabbitBootTest.BrokerResource.class)
class SampleMqRabbitBootTest {
    @Inject
    ConsumedOrderProjection projection;

    @Inject
    ObjectMapper mapper;

    @Test
    void readSharedOrderCreatedContract() throws Exception {
        String json = Files.readString(Path.of("../src/test/fixtures/order-created.json"));
        OrderCreatedEvent event = mapper.readValue(json, OrderCreatedEvent.class);
        assertThat(event.getOrderId()).isEqualTo("17");
        assertThat(event.getOrderNo()).isEqualTo("ORDER-17");
        assertThat(event.getBuyerName()).isEqualTo("买家");
    }

    @BeforeEach
    void resetProjection() {
        projection.clear();
    }

    @Test
    void httpOrderReachesConsumerWithSamePayload() {
        given().get("/orders/missing/projection").then().statusCode(404);
        given().contentType("application/json").body(Map.of("buyerId", "missing"))
                .post("/orders").then().statusCode(400);
        String orderNo = "MQ-" + UUID.randomUUID();
        JsonPath response = given().contentType("application/json")
                .body(Map.of("orderNo", orderNo, "buyerId", "buyer-17", "buyerName", "MQ 买家"))
                .when().post("/orders").then().statusCode(200).extract().jsonPath();
        String orderId = response.getString("id");
        assertThat(orderId).isNotBlank();
        assertThat(response.getString("orderNo")).isEqualTo(orderNo);
        assertThat(response.getString("buyerName")).isEqualTo("MQ 买家");
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            Optional<OrderCreatedPayload> consumed = projection.find(orderId);
            assertThat(consumed).as("listener must project the HTTP-created order").isPresent();
            OrderCreatedPayload event = consumed.orElseThrow();
            assertThat(event.getOrderId()).isEqualTo(orderId);
            assertThat(event.getOrderNo()).isEqualTo(orderNo);
            assertThat(event.getBuyerName()).isEqualTo("MQ 买家");
            assertThat(event.getTopic()).isEqualTo("ORDER");
            assertThat(event.getTag()).isEqualTo("created");
        });
        JsonPath readBack = given().get("/orders/{id}/projection", orderId)
                .then().statusCode(200).extract().jsonPath();
        assertThat(readBack.getString("orderId")).isEqualTo(orderId);
        assertThat(readBack.getString("orderNo")).isEqualTo(orderNo);
    }

    /**
     * 仅适配共享 fixture 的生命周期与 broker 大小写，不复制容器启动。
     */
    public static class BrokerResource implements QuarkusTestResourceLifecycleManager {
        private final RabbitMqQuarkusTestResource fixture = new RabbitMqQuarkusTestResource();

        @Override
        public Map<String, String> start() {
            Map<String, String> config = new HashMap<>(fixture.start());
            config.put("ddd4j.mq.broker", "rabbit");
            return config;
        }

        @Override
        public void stop() {
            fixture.stop();
        }
    }
}
