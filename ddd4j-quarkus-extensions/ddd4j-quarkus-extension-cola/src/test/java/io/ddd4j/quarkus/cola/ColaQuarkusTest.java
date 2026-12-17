package io.ddd4j.quarkus.cola;

import com.alibaba.cola.dto.Response;
import com.alibaba.cola.exception.BizException;
import com.alibaba.cola.exception.SysException;
import io.ddd4j.core.api.ApiCode;
import io.ddd4j.core.api.R;
import io.ddd4j.quarkus.cola.exception.ColaExceptionHandler;
import io.ddd4j.quarkus.cola.exception.ColaSysExceptionHandler;
import io.ddd4j.quarkus.cola.handler.Ddd4jResponseHandler;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * {@link ColaCdiProducer} Quarkus 集成测试：验证 COLA 响应处理器与
 * 异常映射器的 CDI 装配。
 */
@QuarkusTest
class ColaQuarkusTest {

    @Path("/test/cola")
    public static class FailureResource {
        @GET
        @Path("business")
        public String business() {
            throw new BizException("ORDER-01", "订单已取消");
        }

        @GET
        @Path("system")
        public String system() {
            throw new SysException("SYS-01", "服务异常");
        }
    }

    @Inject
    Ddd4jResponseHandler responseHandler;

    @Inject
    ColaExceptionHandler colaExceptionHandler;

    @Inject
    ColaSysExceptionHandler colaSysExceptionHandler;

    @Test
    void handlersShouldBeInjectable() {
        assertNotNull(responseHandler);
        assertNotNull(colaExceptionHandler);
        assertNotNull(colaSysExceptionHandler);
    }

    @Test
    void shouldPreserveHttpAndBusinessStatus() {
        given().get("/test/cola/business").then().statusCode(200)
                .body("code", equalTo(ApiCode.FAIL.getCode()), "msg", equalTo("订单已取消"));
        given().get("/test/cola/system").then().statusCode(500)
                .body("code", equalTo(500), "msg", equalTo("COLA: 服务异常"));
    }

    @Test
    void catchlogShouldRespectDeclaredResponseType() {
        BizException failure = new BizException("ORDER-01", "订单已取消");
        R<?> business = assertInstanceOf(R.class, responseHandler.handle(R.class, failure));
        assertEquals(ApiCode.FAIL.getCode(), business.getCode());
        assertEquals(failure.getMessage(), business.getMsg());
        Response nativeResponse = assertInstanceOf(Response.class, responseHandler.handle(Response.class, failure));
        assertFalse(nativeResponse.isSuccess());
        assertEquals(failure.getErrCode(), nativeResponse.getErrCode());
        assertEquals(failure.getMessage(), nativeResponse.getErrMessage());
    }

    @Test
    void responseHandlerShouldBuildErrorResponse() {
        // 返回类型为 COLA Response 时构造失败响应（success=false + errCode/errMsg）
        Object result = responseHandler.handle(Response.class, "COL-001", "业务校验失败");
        assertNotNull(result);
        Response response = (Response) result;
        assertFalse(response.isSuccess());
        assertNotNull(response.getErrCode());
    }
}
