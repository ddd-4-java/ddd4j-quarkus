package io.ddd4j.quarkus.sample.shiro;

import io.ddd4j.quarkus.sample.testkit.TradeJourney;
import io.quarkus.test.junit.QuarkusTest;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

@QuarkusTest
class TradeAuthorizationTest {

    @ConfigProperty(name = "trade.alice-key")
    String writer;

    @ConfigProperty(name = "trade.bob-key")
    String reader;

    @Test
    void shouldEnforceTenantAndPermissionsAcrossAuthenticatedRequests() {
        given().contentType("text/plain").body("alice").post("/auth/login").then().statusCode(415);
        TradeJourney.authorizedTrade("X-Session-Id", writer, reader);
    }
}
