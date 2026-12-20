package io.ddd4j.quarkus.sample.cqrs;

import io.ddd4j.quarkus.sample.testkit.TradeJourney;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
class TradeCqrsTest {

    @Test
    void shouldOnlyExposeCommittedSnapshotsAfterExplicitProjection() {
        TradeJourney api = new TradeJourney("/orders/trade", Map.of());
        api.place("east");
        api.request("east").get("/orders/A1").then().statusCode(404);
        api.request("east").post("/projections/orders/A1").then().statusCode(200)
                .body("orderState", equalTo("AWAITING_PAYMENT"));
        api.maintain("east");
        api.pay("east");
        api.request("east").get("/orders/A1").then().statusCode(200)
                .body("orderState", equalTo("AWAITING_PAYMENT"));
        api.request("east").post("/projections/orders/A1").then().statusCode(200);
        api.request("east").get("/orders/A1").then().statusCode(200)
                .body("orderState", equalTo("CONFIRMED"), "items[0].quantity", equalTo(2));
        api.request("east").get("/orders/A1/history").then().statusCode(200)
                .body("size()", equalTo(2), "[0].orderState", equalTo("AWAITING_PAYMENT"),
                        "[1].version", equalTo(2), "[1].orderState", equalTo("CONFIRMED"));
        api.request("west").get("/orders/A1/history").then().statusCode(404);
        api.request("west").get("/orders/A1").then().statusCode(404);
        api.request("west").post("/projections/orders/A1").then().statusCode(404);
    }
}
