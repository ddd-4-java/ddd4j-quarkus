package io.ddd4j.quarkus.cola.exception;

import com.alibaba.cola.exception.BizException;
import io.ddd4j.core.api.R;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import lombok.extern.slf4j.Slf4j;

import java.util.Objects;

/**
 * COLA 业务异常处理器（Quarkus 版，JAX-RS {@link ExceptionMapper}）。
 *
 * <p>将 COLA 的 {@link BizException}（业务异常）转换为统一的
 * {@link R}（{@code ApiCode.FAIL}，HTTP 200，业务码为失败）。
 *
 * <p>与 boot 版差异：boot 版基于 Spring MVC（{@code @RestControllerAdvice + @ExceptionHandler}，
 * 继承 {@code BaseExceptionHandler}，一个类承载多个异常处理方法）；JAX-RS 规范要求一个
 * ExceptionMapper 类只映射一种异常类型，故系统异常拆分到
 * {@link ColaSysExceptionHandler}，两个类均由 {@code ColaCdiProducer} 装配
 * （{@link Provider} 标注便于 REST 运行时发现）。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@Provider
@IfBuildProperty(name = "ddd4j.cola.enabled", stringValue = "true", enableIfMissing = true)
@Slf4j
public class ColaExceptionHandler implements ExceptionMapper<BizException> {

    /**
     * 无参构造函数。
     */
    public ColaExceptionHandler() {
    }

    /**
     * 处理 COLA 业务异常。
     *
     * @param ex COLA 业务异常
     * @return 统一响应（业务失败，HTTP 200）
     */
    @Override
    public Response toResponse(BizException ex) {
        log.warn("COLA 业务异常: errCode={}, message={}", ex.getErrCode(), ex.getMessage());
        String message = Objects.nonNull(ex.getMessage()) ? ex.getMessage() : "COLA 业务异常";
        return Response.ok(R.fail(message))
                .type(MediaType.APPLICATION_JSON_TYPE)
                .build();
    }
}
