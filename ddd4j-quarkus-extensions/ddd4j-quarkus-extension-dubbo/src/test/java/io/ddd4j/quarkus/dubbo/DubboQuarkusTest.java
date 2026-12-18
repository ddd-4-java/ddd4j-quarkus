package io.ddd4j.quarkus.dubbo;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import org.apache.dubbo.config.ApplicationConfig;
import org.apache.dubbo.config.ProtocolConfig;
import org.apache.dubbo.config.RegistryConfig;
import org.apache.dubbo.rpc.RpcException;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * {@link DubboCdiProducer} Quarkus 集成测试：验证 Dubbo 配置对象的 CDI 装配
 * 与默认值暴露（不启动真实注册中心/服务）。
 */
@QuarkusTest
class DubboQuarkusTest {

    @Path("/test/dubbo")
    public static class FailureResource {
        @GET
        @Path("{code}")
        public String fail(@PathParam("code") int code) {
            throw new RpcException(code, "请求失败\r\n内部诊断信息");
        }
    }

    @Test
    void shouldMapRpcStatusAndReturnOnlyFirstLine() {
        assertRpcFailure(RpcException.TIMEOUT_EXCEPTION, 504);
        assertRpcFailure(RpcException.TIMEOUT_TERMINATE, 504);
        assertRpcFailure(RpcException.LIMIT_EXCEEDED_EXCEPTION, 504);
        assertRpcFailure(RpcException.NETWORK_EXCEPTION, 503);
        assertRpcFailure(RpcException.FORBIDDEN_EXCEPTION, 503);
        assertRpcFailure(RpcException.METHOD_NOT_FOUND, 404);
        assertRpcFailure(RpcException.NO_INVOKER_AVAILABLE_AFTER_FILTER, 404);
        assertRpcFailure(RpcException.SERIALIZATION_EXCEPTION, 400);
        assertRpcFailure(RpcException.VALIDATION_EXCEPTION, 400);
        assertRpcFailure(RpcException.BIZ_EXCEPTION, 500);
        assertRpcFailure(RpcException.UNKNOWN_EXCEPTION, 500);
    }

    private void assertRpcFailure(int rpcCode, int status) {
        given().get("/test/dubbo/{code}", rpcCode).then().statusCode(status)
                .body("code", equalTo(status), "msg", equalTo("Dubbo: 请求失败"));
    }

    @Inject
    DubboConfig dubboConfig;

    @Inject
    ApplicationConfig applicationConfig;

    @Inject
    RegistryConfig registryConfig;

    @Inject
    ProtocolConfig protocolConfig;

    @Test
    void beansShouldBeInjectable() {
        assertNotNull(dubboConfig);
        assertNotNull(applicationConfig);
        assertNotNull(registryConfig);
        assertNotNull(protocolConfig);
    }

    @Test
    void protocolShouldUseDubboDefault() {
        // DubboConfig.protocol().name() 默认 "dubbo"
        assertEquals("dubbo", protocolConfig.getName());
    }

    @Test
    void exceptionMapperShouldBePresent() {
        // DubboExceptionMapper 以 @Provider 注册，验证类可加载
        assertNotNull(DubboExceptionMapper.class);
    }
}
