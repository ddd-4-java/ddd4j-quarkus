package io.ddd4j.quarkus.cola.handler;

import com.alibaba.cola.catchlog.ResponseHandlerI;
import com.alibaba.cola.dto.Response;
import com.alibaba.cola.exception.BaseException;
import io.ddd4j.core.api.R;
import lombok.extern.slf4j.Slf4j;

import java.util.Objects;

/**
 * COLA catchlog 的 ResponseHandler 扩展（Quarkus 版）。
 *
 * <p>按调用方声明的返回类型构造失败结果。{@link R} 使用核心失败码，
 * 原生 COLA {@link Response} 保留异常的业务码和消息。其他类型返回 null。
 *
 * <p>与 boot 版差异：boot 版标注 {@code @Component @Order(0)}（Spring），Quarkus 版为纯
 * Java 类，由 {@code ColaCdiProducer} 装配为 CDI Bean，无 Spring 注解。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@Slf4j
public class Ddd4jResponseHandler implements ResponseHandlerI {

    /**
     * 无参构造函数。
     */
    public Ddd4jResponseHandler() {
    }

    @Override
    public Object handle(Class returnType, String errCode, String errMsg) {
        log.debug("COLA catchlog 捕获异常: errCode={}, errMsg={}", errCode, errMsg);

        // 如果返回类型是 ddd4j 的 R，直接构造
        if (R.class.isAssignableFrom(returnType)) {
            return R.fail(errMsg);
        }

        // 如果返回类型是 COLA 的 Response，构造 COLA 格式（保持兼容）
        if (Response.class.isAssignableFrom(returnType)) {
            try {
                Response response = (Response) returnType.getDeclaredConstructor().newInstance();
                response.setSuccess(false);
                response.setErrCode(errCode);
                response.setErrMessage(errMsg);
                return response;
            } catch (Exception e) {
                log.warn("无法构造 COLA Response: {}", returnType.getName(), e);
            }
        }

        // 兜底：返回 null（catchlog 会记录）
        return null;
    }

    /**
     * 处理 COLA BaseException 的重载方法。
     *
     * <p>从异常中提取 errCode 和 errMsg，委托给主方法。
     *
     * @param returnType 返回类型
     * @param exception  COLA 异常
     * @return 构造的响应对象
     */
    public Object handle(Class returnType, BaseException exception) {
        // 保留 COLA 原生 Response 在异常无业务码时已有的字符串契约。
        String errCode = Objects.nonNull(exception.getErrCode()) ? exception.getErrCode() : "SC_FAIL";
        String errMsg = Objects.nonNull(exception.getMessage()) ? exception.getMessage() : "COLA 业务异常";
        return handle(returnType, errCode, errMsg);
    }
}
