package io.ddd4j.quarkus.sample.shiro;

import io.ddd4j.quarkus.sample.auth.common.TradeSessionRequired;
import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;
import jakarta.ws.rs.core.HttpHeaders;
import org.apache.shiro.subject.ExecutionException;

/** 在请求线程绑定主体，业务抛错时也恢复原上下文，避免线程复用泄露身份。 */
@TradeSessionRequired
@Interceptor
@Priority(Interceptor.Priority.APPLICATION)
public class ShiroRequestScope {

    /** 由 CDI 创建并注入当前宿主的依赖。 */
    public ShiroRequestScope() {
    }

    @Inject
    ShiroSessions sessions;

    @Inject
    HttpHeaders headers;

    @AroundInvoke
    Object withSubject(InvocationContext invocation) throws Exception {
        try {
            return sessions.invoke(invocation, headers.getHeaderString("X-Session-Id"));
        } catch (ExecutionException failure) {
            // 保留 REST 异常与业务异常的原有映射。
            if (failure.getCause() instanceof Exception) {
                throw (Exception) failure.getCause();
            }
            throw failure;
        }
    }
}
