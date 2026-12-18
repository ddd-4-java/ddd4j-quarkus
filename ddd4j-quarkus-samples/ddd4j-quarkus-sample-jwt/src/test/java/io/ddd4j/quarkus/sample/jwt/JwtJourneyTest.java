package io.ddd4j.quarkus.sample.jwt;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
class JwtJourneyTest {
    private String login(String user) {
        return given().formParam("user", user).formParam("password", "local-test-only")
                .post("/login").then().statusCode(200).extract().asString();
    }

    @Test
    void verifiesIdentityAndRevocation() {
        given().header("uid", "alice").get("/me").then().statusCode(401);
        given().formParam("user", "alice").formParam("password", "wrong").post("/login").then().statusCode(401);
        String token = login("alice");
        given().auth().oauth2(token).header("uid", "mallory").get("/me").then().body(equalTo("alice"));
        given().auth().oauth2(token).post("/logout").then().statusCode(204);
        given().auth().oauth2(token).get("/me").then().statusCode(401);
    }

    @Test
    void tradesWithRoleOwnerAndTenantChecks() {
        String buyer = login("alice");
        String operator = login("bob");
        String id = given().auth().oauth2(buyer).post("/orders").then().statusCode(200).extract().asString();
        String order = "/orders/" + id;
        given().auth().oauth2(operator).post(order + "/ship").then().statusCode(409);
        given().auth().oauth2(login("mallory")).post(order + "/pay").then().statusCode(404);
        given().auth().oauth2(login("carol")).post(order + "/pay").then().statusCode(403);
        given().auth().oauth2(buyer).post(order + "/pay").then().body(equalTo("PAID"));
        given().auth().oauth2(buyer).post(order + "/ship").then().statusCode(403);
        given().auth().oauth2(operator).post(order + "/ship").then().body(equalTo("SHIPPED"));
    }
}
