package io.ddd4j.quarkus.sample.auth.shiro;

import io.ddd4j.quarkus.sample.auth.common.DemoMembers;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertFalse;

@QuarkusTest
class DemoAccountTest {

    @Inject
    DemoMembers members;

    @Test
    void unknownAccountCannotObtainSession() {
        given().contentType("text/plain").body("unknown").post("/auth/login")
                .then().statusCode(403);
    }

    @Test
    void realmCredentialsStayOnTheServer() {
        String credential = members.credential("alice").orElseThrow();
        assertFalse(credential.isBlank());
        assertFalse(credential.equals(members.credential("bob").orElseThrow()));
        String response = given().contentType("text/plain").body("alice").post("/auth/login")
                .then().statusCode(200).extract().asString();
        assertFalse(response.contains(credential));
    }
}
