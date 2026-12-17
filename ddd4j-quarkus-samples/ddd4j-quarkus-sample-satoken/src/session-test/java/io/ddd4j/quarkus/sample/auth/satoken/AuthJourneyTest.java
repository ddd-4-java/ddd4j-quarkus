package io.ddd4j.quarkus.sample.auth.satoken;

import io.ddd4j.quarkus.sample.testkit.SessionJourney;
import io.quarkus.test.junit.QuarkusTest;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * 验证真实 HTTP 登录、跨请求会话恢复、授权与注销，防止只启动成功却无法使用的示例。
 */
@QuarkusTest
class AuthJourneyTest {

    @ConfigProperty(name = "sample.auth.lite", defaultValue = "false")
    boolean lite;

    @ConfigProperty(name = "trade.alice-key")
    Optional<String> writer;

    @ConfigProperty(name = "trade.bob-key")
    Optional<String> reader;

    private SessionJourney journey;

    @BeforeEach
    void setUp() {
        journey = new SessionJourney("satoken", lite, writer.orElse(""), reader.orElse(""));
    }

    @Test
    void loginShouldRestoreOnlyItsOwnSessionAndLogoutShouldRevokeToken() {
        journey.verifySession();
    }

    @Test
    void interleavedSessionsAndExceptionalRequestShouldRemainIsolated() {
        String aliceToken = journey.login("alice");
        String bobToken = journey.login("bob");
        try {
            journey.assertCurrentUser(aliceToken, "alice");
            journey.assertCurrentUser(bobToken, "bob");
            journey.assertCurrentUser(aliceToken, "alice");

            String requestId = UUID.randomUUID().toString();
            given().header("satoken", aliceToken).queryParam("requestId", requestId)
                    .queryParam("expectedLoginId", "alice")
                    .get("/auth/test/isolation/fail")
                    .then().statusCode(500);

            given().queryParam("requestId", requestId).get("/auth/test/isolation/observation")
                    .then().statusCode(200).body("observedLoginId", equalTo("alice"))
                    .body("requestEnded", equalTo(true))
                    .body("currentRequestAuthenticated", equalTo(false));
            journey.assertCurrentUser(bobToken, "bob");
            journey.assertCurrentUser(aliceToken, "alice");
        } finally {
            journey.logout(aliceToken);
            journey.logout(bobToken);
        }
    }
}
