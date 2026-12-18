package io.ddd4j.quarkus.auth.jwt;

import io.ddd4j.core.auth.AuthPrincipal;
import io.ddd4j.core.subject.Subject;
import io.quarkus.test.junit.QuarkusTest;

import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;

/** 校验原生 JWT、Quarkus 角色和 DDD4J 请求主体的一致性。 */
@QuarkusTest
class JwtSubjectProviderQuarkusTest {

    private static String adminToken() throws Exception {
        return JwtSubjectTest.sign(c -> c.setStringListClaim("groups", "admin"));
    }

    @Test
    void rejectsUntrustedHeadersAndInvalidTokens() throws Exception {
        given().header("uid", "admin").when().get("/jwt-subject").then().statusCode(401);
        given().auth().oauth2(adminToken()).header("site", "tenant-B").get("/jwt-subject").then().statusCode(401);
        given().auth().oauth2("bad").get("/jwt-subject").then().statusCode(401);
        given().auth().oauth2(JwtSubjectTest.sign(c -> c.setStringListClaim("groups", "user")))
                .get("/jwt-subject").then().statusCode(403);
    }

    @Test
    void requestScopedJwtSubjectInjectedWithPrincipalFromTokenAndHeaders() throws Exception {
        String token = adminToken();

        given()
                .header("Authorization", "Bearer " + token)
                .header("site", "tenant-A")
                .when().get("/jwt-subject")
                .then()
                .statusCode(200)
                // principal 来自 JWT sub claim
                .body(containsString("\"loginId\":\"user-1001\""))
                // 角色来自 JWT groups
                .body(containsString("\"roles\":\"admin\""))
                .body(containsString("\"hasAdminRole\":true"))
                // SubjectKit 静态门面与 provider 解析到同一主体
                .body(containsString("\"kitLoginId\":\"user-1001\""))
                .body(containsString("\"providerLoginId\":\"user-1001\""))
                // 租户来自验签后的声明
                .body(containsString("\"tenantId\":\"tenant-A\""));
    }

    @Test
    void missingTokenRejectedByRolesAllowed() {
        given()
                .when().get("/jwt-subject")
                .then()
                .statusCode(401);
    }

    @Test
    void providerFallsBackToEmptySubjectOutsideRequestScope() {
        JwtSubjectProvider provider = new JwtSubjectProvider();

        Subject subject = provider.getSubject();

        assertThat(subject).isNotNull();
        // 非请求线程兜底：principal 非空但 loginId 为空、未认证、无角色
        AuthPrincipal principal = subject.getPrincipal();
        assertThat(principal).isNotNull();
        assertThat(principal.getLoginId()).isNull();
        assertThat(subject.isAuthenticated()).isFalse();
        assertThat(subject.hasRole("admin")).isFalse();
    }
}
