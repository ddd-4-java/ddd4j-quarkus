package io.ddd4j.quarkus.sample.auth.common;

import jakarta.interceptor.InterceptorBinding;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Sa-Token 使用扩展的请求上下文，Shiro 通过此绑定包围每次 REST 调用。 */
@InterceptorBinding
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface TradeSessionRequired {
}
