package io.ddd4j.quarkus.sample.testkit;

import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** 用相同的 HTTP 契约检查不同宿主，不直接调用业务 Bean。 */
public final class TradeJourney {

    /** 门店 7 的茶礼及初始规格。 */
    public static final String GOODS = "{\"shopId\":7,\"spuName\":\"茶礼\",\"skuCode\":\"tea-a\","
            + "\"skuName\":\"单盒\",\"salePriceCent\":1250}";
    /** 购买两份单盒茶礼。 */
    public static final String ORDER = "{\"shopId\":7,\"items\":[{\"skuCode\":\"tea-a\",\"quantity\":2}]}";
    /** 按订单总额支付。 */
    public static final String PAYMENT = "{\"paidAmountCent\":2500}";
    /** 受保护的商品交易路径。 */
    public static final String SECURED = "/orders/trade";

    private final String root;
    private final Map<String, String> headers;

    /**
     * 为当前宿主和身份创建请求场景。
     *
     * @param root 业务根路径
     * @param headers 宿主认证请求头
     */
    public TradeJourney(String root, Map<String, String> headers) {
        this.root = root;
        this.headers = headers;
    }

    /**
     * 创建带租户且使用 JSON 的请求。
     *
     * @param tenant 当前租户
     * @return 待发送的请求
     */
    public RequestSpecification request(String tenant) {
        return given().basePath(root).headers(headers).contentType(ContentType.JSON).header("X-Tenant-Id", tenant);
    }

    /**
     * 建档后读取规格并按成交价下单。
     *
     * @param tenant 当前租户
     */
    public void place(String tenant) {
        request(tenant).body(GOODS).post("/goods/tea").then().statusCode(201)
                .body("id", notNullValue(), "spuCode", equalTo("tea"), "tenantId", equalTo(tenant));
        request(tenant).get("/goods/tea").then().statusCode(200)
                .body("skus[0].salePriceCent", equalTo(1250), "skus[0].skuCode", equalTo("tea-a"));
        request(tenant).body(ORDER).post("/orders/A1").then().statusCode(201)
                .body("orderState", equalTo("AWAITING_PAYMENT"), "grossAmountCent", equalTo(2500),
                        "items[0].productNameSnapshot", equalTo("茶礼"), "items[0].unitPriceCent", equalTo(1250));
    }

    /**
     * 检查商品变更与历史成交快照的隔离。
     *
     * @param tenant 当前租户
     */
    public void maintain(String tenant) {
        request(tenant).body("{\"spuName\":\"新茶礼\"}").put("/goods/tea")
                .then().statusCode(200).body("spuName", equalTo("新茶礼"));
        request(tenant).body("{\"onSale\":false}").put("/goods/tea/sale")
                .then().statusCode(200).body("isOnSale", equalTo(0));
        request(tenant).body(ORDER).post("/orders/A2").then().statusCode(404);
        request(tenant).body("{\"onSale\":true}").put("/goods/tea/sale").then().statusCode(200);
        request(tenant).body("{\"skus\":[{\"skuCode\":\"gift\",\"skuName\":\"礼盒\",\"salePriceCent\":3600}]}")
                .post("/goods/tea/skus").then().statusCode(200).body("skus.size()", equalTo(2));
        request(tenant).body("{\"prices\":{\"tea-a\":950,\"missing\":200}}")
                .put("/goods/tea/skus/prices").then().statusCode(404);
        request(tenant).body("{\"prices\":{\"tea-a\":12.5}}").put("/goods/tea/skus/prices")
                .then().statusCode(400);
        request(tenant).get("/goods/tea").then().statusCode(200).body("skus[0].salePriceCent", equalTo(1250));
        request(tenant).body("{\"prices\":{\"tea-a\":950,\"gift\":3400}}").put("/goods/tea/skus/prices")
                .then().statusCode(200).body("skus[1].salePriceCent", equalTo(3400));
        request(tenant).body(ORDER).post("/orders/A2").then().statusCode(201)
                .body("grossAmountCent", equalTo(1900), "items[0].productNameSnapshot", equalTo("新茶礼"));
        request(tenant).queryParam("name", "新茶").get("/goods").then().statusCode(200)
                .body("total", equalTo(1), "records[0].skus.size()", equalTo(2));
        request(tenant).body("[\"tea\",\"unknown\"]").post("/goods/query/batch").then().statusCode(200)
                .body("size()", equalTo(1), "[0].spuCode", equalTo("tea"));
        request(tenant).delete("/goods/tea/skus/gift").then().statusCode(200).body("skus.size()", equalTo(1));
        request(tenant).delete("/goods/tea/skus/tea-a").then().statusCode(400);
        request(tenant).delete("/goods/tea").then().statusCode(200);
        request(tenant).get("/goods/tea").then().statusCode(404);
        request(tenant).body(ORDER).post("/orders/A3").then().statusCode(404);
        request(tenant).get("/orders?state=AWAITING_PAYMENT&page=2&size=1").then().statusCode(200)
                .body("total", equalTo(2), "records[0].orderNo", equalTo("A1"),
                        "records[0].items[0].unitPriceCent", equalTo(1250),
                        "records[0].items[0].productNameSnapshot", equalTo("茶礼"));
    }

    /**
     * 检查支付校验、同额重试和金额冲突。
     *
     * @param tenant 当前租户
     */
    public void pay(String tenant) {
        request(tenant).post("/orders/A1/fulfill").then().statusCode(409);
        request(tenant).body(PAYMENT).post("/orders/A1/payment").then().statusCode(400);
        request(tenant).header("Idempotency-Key", "pay-a").body("{\"paidAmountCent\":0.1}")
                .post("/orders/A1/payment").then().statusCode(400);
        request(tenant).header("Idempotency-Key", "pay-a").body("{\"paidAmountCent\":1}")
                .post("/orders/A1/payment").then().statusCode(409);
        String paidTime = request(tenant).header("Idempotency-Key", "pay-a").body(PAYMENT)
                .post("/orders/A1/payment").then().statusCode(200)
                .body("orderState", equalTo("CONFIRMED"), "paidAmountCent", equalTo(2500))
                .extract().jsonPath().getString("paidTime");
        assertFalse(paidTime.isBlank());
        String replay = request(tenant).header("Idempotency-Key", "pay-a").body(PAYMENT)
                .post("/orders/A1/payment").then().statusCode(200).extract().jsonPath().getString("paidTime");
        assertEquals(paidTime, replay);
        request(tenant).header("Idempotency-Key", "pay-a").body("{\"paidAmountCent\":2499}")
                .post("/orders/A1/payment").then().statusCode(409);
    }

    /**
     * 检查履约后不能再取消订单。
     *
     * @param tenant 当前租户
     */
    public void fulfill(String tenant) {
        request(tenant).post("/orders/A1/fulfill").then().statusCode(200)
                .body("fulfillmentState", equalTo("FULFILLED"));
        request(tenant).post("/orders/A1/cancel").then().statusCode(409);
        request(tenant).get("/orders/A1").then().statusCode(200)
                .body("fulfillmentState", equalTo("FULFILLED"), "items[0].quantity", equalTo(2));
    }

    /** 在独立存储宿主上校验完整交易，包含跨租户拒绝和履约后的支付重试。 */
    public static void verifyStore() {
        TradeJourney api = new TradeJourney("/api", Map.of());
        given().get("/api/goods").then().statusCode(400);
        api.place("east");
        api.request("west").get("/goods/tea").then().statusCode(404);
        api.request("west").get("/orders/A1").then().statusCode(404);
        api.request("east").body(ORDER).post("/orders/A1").then().statusCode(409);
        api.maintain("east");
        api.pay("east");
        api.fulfill("east");
        api.request("east").header("Idempotency-Key", "pay-a").body(PAYMENT)
                .post("/orders/A1/payment").then().statusCode(200)
                .body("fulfillmentState", equalTo("PENDING"), "paidAmountCent", equalTo(2500));
        api.request("east").header("Idempotency-Key", "other").body(PAYMENT)
                .post("/orders/A1/payment").then().statusCode(409);
        api.request("east").get("/orders/A1").then().statusCode(200)
                .body("fulfillmentState", equalTo("FULFILLED"));
        api.request("east").post("/orders/A2/cancel").then().statusCode(200)
                .body("orderState", equalTo("CANCELLED"));
        api.request("east").post("/orders/A2/fulfill").then().statusCode(409);
    }

    /**
     * 校验真实会话、授权与身份隔离。
     *
     * @param header 会话令牌头名称
     * @param writerKey 商户测试口令
     * @param readerKey 只读账号测试口令
     */
    public static void authorizedTrade(String header, String writerKey, String readerKey) {
        given().header("X-Tenant-Id", "east").get(SECURED + "/orders/A1").then().statusCode(401);
        login("other", writerKey, 401);
        login("alice", readerKey, 401);
        String alice = login("alice", writerKey, 200);
        String bob = login("bob", readerKey, 200);
        TradeJourney writer = new TradeJourney(SECURED, Map.of(header, alice));
        TradeJourney reader = new TradeJourney(SECURED, Map.of(header, bob));
        writer.request("west").body(GOODS).post("/goods/tea").then().statusCode(403);
        reader.request("east").body(GOODS).post("/goods/tea").then().statusCode(403);
        writer.place("east");
        reader.request("east").get("/orders/A1").then().statusCode(200).body("orderNo", equalTo("A1"));
        reader.request("east").post("/orders/A1/cancel").then().statusCode(403);
        reader.request("east").header("Idempotency-Key", "pay-a").body(PAYMENT)
                .post("/orders/A1/payment").then().statusCode(403);
        reader.request("east").delete("/goods/tea").then().statusCode(403);
        writer.maintain("east");
        writer.pay("east");
        writer.fulfill("east");
        given().header(header, alice).post("/auth/logout").then().statusCode(204);
        writer.request("east").get("/orders/A1").then().statusCode(401);
        reader.request("east").get("/orders/A1").then().statusCode(200);
        given().header(header, bob).post("/auth/logout").then().statusCode(204);
    }

    private static String login(String user, String key, int expected) {
        return given().contentType(ContentType.JSON).body(Map.of("username", user, "password", key))
                .post("/auth/login").then().statusCode(expected).extract().jsonPath().getString("token");
    }
}
