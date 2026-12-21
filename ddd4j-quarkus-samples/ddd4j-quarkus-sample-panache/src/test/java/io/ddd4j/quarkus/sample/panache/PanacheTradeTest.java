package io.ddd4j.quarkus.sample.panache;

import io.agroal.api.AgroalDataSource;
import io.ddd4j.core.ddd.repository.RepositoryRegistry;
import io.ddd4j.core.exception.BizRuntimeException;
import io.ddd4j.quarkus.sample.testkit.TradeJourney;
import io.ddd4j.quarkus.sample.domain.goods.model.GoodsSpu;
import io.ddd4j.quarkus.sample.domain.goods.query.GoodsSpuQuery;
import io.ddd4j.quarkus.sample.domain.trade.event.TradeOrderPaymentConfirmed;
import io.ddd4j.quarkus.sample.domain.trade.repository.TradeSession;
import io.ddd4j.quarkus.sample.testkit.TradePersistenceAssertions;
import io.quarkus.runtime.configuration.ConfigUtils;
import io.restassured.path.json.JsonPath;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import io.quarkus.test.TestTransaction;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static io.ddd4j.quarkus.sample.testkit.TradeJourney.GOODS;
import static io.ddd4j.quarkus.sample.testkit.TradeJourney.ORDER;
import static io.ddd4j.quarkus.sample.testkit.TradeJourney.PAYMENT;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class PanacheTradeTest {

    private final TradeJourney api = new TradeJourney("/api", Map.of());
    private static final AtomicInteger PAYMENTS = new AtomicInteger();

    @Inject
    TradeSession.Transactions transactions;

    @Inject
    EntityManager manager;

    @Inject
    AgroalDataSource dataSource;

    @Test
    @TestTransaction
    void shouldPersistEncryptedFieldAndRestoreItOnLoad() {
        ProtectedOrderNote note = new ProtectedOrderNote();
        note.id = 617L;
        note.content = "delivery note";
        manager.persist(note);
        manager.flush();
        manager.clear();
        String stored = (String) manager.createNativeQuery(
                "select content from trade_test_note where id = 617").getSingleResult();
        assertTrue(stored.startsWith("test:"));
        assertEquals("delivery note", manager.find(ProtectedOrderNote.class, 617L).content);
    }

    @Test
    void shouldUseSelectedDatabase() throws SQLException {
        String expected = ConfigUtils.isProfileActive("panachemysql") ? "MySQL" : "H2";
        try (Connection connection = dataSource.getConnection()) {
            assertEquals(expected, connection.getMetaData().getDatabaseProductName());
        }
    }

    void payment(@Observes TradeOrderPaymentConfirmed confirmed) {
        if ("parallel".equals(confirmed.getTenantId())) {
            PAYMENTS.incrementAndGet();
        }
    }

    @Test
    void shouldPersistTheSameTradeAcrossTransactions() {
        TradePersistenceAssertions.verify(transactions);
    }

    @Test
    void shouldPersistGoodsAndReloadSku() {
        api.place("east");
        api.request("west").get("/orders/A1").then().statusCode(404);
        api.request("west").get("/goods/tea").then().statusCode(404);
        api.request("west").body(ORDER).post("/orders/A1").then().statusCode(404);
        api.place("west");
        api.maintain("east");
        api.pay("east");
        api.fulfill("east");
        api.request("west").get("/orders/A1").then().statusCode(200)
                .body("orderState", equalTo("AWAITING_PAYMENT"));
        api.request("west").post("/orders/A1/cancel").then().statusCode(200)
                .body("orderState", equalTo("CANCELLED"), "refundState", equalTo("NONE"));
        api.request("west").header("Idempotency-Key", "late").body(PAYMENT)
                .post("/orders/A1/payment").then().statusCode(409);
    }

    @Test
    void shouldRollbackParentWhenSkuConflictsAndRejectInvalidRequests() {
        given().contentType("application/json").body(GOODS).post("/api/goods/tea").then().statusCode(400);
        api.request("rollback").body(GOODS).post("/goods/tea").then().statusCode(201);
        api.request("rollback").body(GOODS).post("/goods/other").then().statusCode(409);
        api.request("rollback").get("/goods/other").then().statusCode(404);
        api.request("rollback").body(ORDER.replace("\"shopId\":7", "\"shopId\":8"))
                .post("/orders/A1").then().statusCode(404);
        api.request("rollback").body(ORDER.replace("\"quantity\":2", "\"quantity\":0"))
                .post("/orders/A1").then().statusCode(400);
        api.request("rollback").get("/orders/A1").then().statusCode(404);
        api.request("rollback").body(GOODS.replace("tea-a", "tea-b")).post("/goods/other")
                .then().statusCode(201);
    }

    @Test
    void shouldScopeRichQueriesAndCommitExactlyOneOutboxEntry() {
        api.place("scope");
        api.request("scope").body(ORDER).post("/orders/A1").then().statusCode(409);
        transactions.execute("scope", session -> {
            assertSame(session.goods(), RepositoryRegistry.repository(GoodsSpu.class));
            assertSame(session.goods(), RepositoryRegistry.repositoryForQuery(GoodsSpuQuery.class));
            assertTrue(new GoodsSpuQuery("scope", "tea").findExactlyOne().isPresent());
            String message = manager.createQuery("select o.payload from OutboxRecordEntity o "
                    + "where o.tenantId = :tenant and o.destination = :topic", String.class)
                    .setParameter("tenant", "scope").setParameter("topic", "trade.orders").getSingleResult();
            JsonPath envelope = JsonPath.from(message);
            assertEquals("trade.order-placed", envelope.getString("eventType"));
            assertEquals("A1", envelope.getString("aggregateId"));
            String occurredAt = assertInstanceOf(String.class, envelope.get("occurredAt"));
            assertEquals(occurredAt, Instant.parse(occurredAt).toString());
            assertTrue(message.contains("trade.order-placed"));
            assertTrue(message.contains("A1"));
            return null;
        });
        assertThrows(BizRuntimeException.class, () -> RepositoryRegistry.repository(GoodsSpu.class));
        api.request("scope").get("/goods?page=1&size=1").then().statusCode(200)
                .body("total", equalTo(1), "records[0].spuCode", equalTo("tea"));
        given().get("/api/goods").then().statusCode(400);
        api.request("scope").body("[]").post("/goods/query/batch").then().statusCode(400);
        api.request("scope").get("/goods?size=0").then().statusCode(400);
    }

    @Test
    void shouldMatchWholeShopIdsWhenLoadingAnOffer() {
        String tenant = "shops";
        String shop17 = "\"shopId\":17";
        api.request(tenant).body(GOODS.replace("\"shopId\":7", shop17))
                .post("/goods/tea").then().statusCode(201);
        api.request(tenant).body(ORDER).post("/orders/A1").then().statusCode(404);
        api.request(tenant).get("/orders/A1").then().statusCode(404);
        api.request(tenant).body(ORDER.replace("\"shopId\":7", shop17))
                .post("/orders/A1").then().statusCode(201)
                .body("grossAmountCent", equalTo(2500));
    }

    @Test
    void shouldReplayFirstPaymentAfterFulfillmentAndRejectAnotherKey() {
        String tenant = "receipt";
        api.place(tenant);
        Object first = api.request(tenant).header("Idempotency-Key", "first").body(PAYMENT)
                .post("/orders/A1/payment").then().statusCode(200)
                .body("orderState", equalTo("CONFIRMED")).extract().jsonPath().get("paidTime");
        api.request(tenant).post("/orders/A1/fulfill").then().statusCode(200);
        api.request(tenant).header("Idempotency-Key", "first").body(PAYMENT)
                .post("/orders/A1/payment").then().statusCode(200)
                .body("paidTime", equalTo(first), "fulfillmentState", equalTo("PENDING"));
        api.request(tenant).header("Idempotency-Key", "different").body(PAYMENT)
                .post("/orders/A1/payment").then().statusCode(409);
        api.request(tenant).get("/orders/A1").then().statusCode(200)
                .body("fulfillmentState", equalTo("FULFILLED"));
    }

    @Test
    void shouldSerializePaymentRetriesAndRefundOnlyOnce() {
        api.place("parallel");
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(this::pay);
        assertEquals(200, pay());
        assertEquals(200, first.join());
        assertEquals(1, PAYMENTS.get());
        api.request("parallel").post("/orders/A1/cancel").then().statusCode(200)
                .body("orderState", equalTo("CANCELLED"), "refundState", equalTo("PROCESSING"));
        api.request("parallel").post("/orders/A1/cancel").then().statusCode(200)
                .body("refundState", equalTo("PROCESSING"));
    }

    private int pay() {
        return api.request("parallel").header("Idempotency-Key", "same").body(PAYMENT)
                .post("/orders/A1/payment").statusCode();
    }
}
