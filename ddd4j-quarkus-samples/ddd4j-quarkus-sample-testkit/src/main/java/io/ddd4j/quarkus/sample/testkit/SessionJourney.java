package io.ddd4j.quarkus.sample.testkit;

import io.restassured.response.ValidatableResponse;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;

/** 两种认证后端的 HTTP 会话契约。登录协议由测试配置指定，不根据响应降级。 */
public final class SessionJourney {

    private final String header;
    private final boolean lite;
    private final String role;
    private final String permission;
    private final Map<String, String> keys;

    /**
     * 构建当前后端的请求与预期授权。
     * @param header 会话请求头
     * @param lite 是否使用轻量登录契约
     * @param writer 交易写入账号的测试口令
     * @param reader 只读账号的测试口令
     */
    public SessionJourney(String header, boolean lite, String writer, String reader) {
        this.header = header;
        this.lite = lite;
        role = lite ? "user" : "merchant";
        permission = lite ? "profile:read" : "trade:read";
        keys = Map.of("alice", writer, "bob", reader);
    }

    /**
     * 校验登录响应。
     * @param userId 账号标识
     * @return 已验证的令牌
     */
    public String login(String userId) {
        ValidatableResponse result;
        if (lite) {
            result = given().contentType("text/plain").body(userId).post("/auth/login")
                    .then().statusCode(200).body("principal.loginId", equalTo(userId));
        } else {
            result = given().contentType("application/json")
                    .body(Map.of("username", userId, "password", keys.get(userId))).post("/auth/login")
                    .then().statusCode(200).body("tenantId", equalTo("east"))
                    .body("role", equalTo("alice".equals(userId) ? "merchant" : "reader"));
        }
        return result.body("token", not(blankOrNullString())).extract().path("token");
    }

    /**
     * 校验会话对应的当前用户。
     * @param token 会话令牌
     * @param userId 预期账号
     */
    public void assertCurrentUser(String token, String userId) {
        given().header(header, token).get("/auth/me")
                .then().statusCode(200).body("authenticated", equalTo(true))
                .body("loginId", equalTo(userId)).body("userId", equalTo(userId));
    }

    /**
     * 核对各模式独立的注销契约。
     * @param token 待注销的令牌
     */
    public void logout(String token) {
        ValidatableResponse result = given().header(header, token).post("/auth/logout").then();
        if (lite) {
            result.statusCode(200).body("success", equalTo(true));
        } else {
            result.statusCode(204);
        }
    }

    /** 检查匿名请求、会话恢复、角色与权限正反例及注销后的旧令牌。 */
    public void verifySession() {
        given().get("/auth/status").then().statusCode(200).body("login", equalTo(false));
        given().get("/auth/me").then().statusCode(200).body("authenticated", equalTo(false));

        String token = login("alice");
        try {
            given().header(header, token).get("/auth/status")
                    .then().statusCode(200).body("login", equalTo(true));
            given().header(header, token).get("/auth/me")
                    .then().statusCode(200).body("authenticated", equalTo(true))
                    .body("loginId", equalTo("alice")).body("userId", equalTo("alice"));
            given().header(header, token).queryParam("role", role).get("/auth/check/role")
                    .then().statusCode(200).body("role", equalTo(role)).body("has", equalTo(true));
            given().header(header, token).queryParam("role", "admin").get("/auth/check/role")
                    .then().statusCode(200).body("has", equalTo(false));
            given().header(header, token).queryParam("permission", permission)
                    .get("/auth/check/permission").then().statusCode(200)
                    .body("permission", equalTo(permission)).body("has", equalTo(true));
            given().header(header, token).queryParam("permission", "admin:write")
                    .get("/auth/check/permission").then().statusCode(200).body("has", equalTo(false));

            // 相邻请求不携带令牌或携带伪造令牌时，不得继承线程上的上一位用户。
            given().get("/auth/status").then().statusCode(200).body("login", equalTo(false));
            given().get("/auth/me").then().statusCode(200).body("authenticated", equalTo(false));
            given().header(header, "invalid-token").get("/auth/me")
                    .then().statusCode(200).body("authenticated", equalTo(false));
        } finally {
            logout(token);
        }
        given().header(header, token).get("/auth/status")
                .then().statusCode(200).body("login", equalTo(false));
        given().header(header, token).get("/auth/me")
                .then().statusCode(200).body("authenticated", equalTo(false));
        given().header(header, token).queryParam("permission", permission)
                .get("/auth/check/permission").then().statusCode(200).body("has", equalTo(false));
    }
}
