package io.ddd4j.quarkus.sample.app.rbac;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标识接口实际执行的业务动作，鉴权宿主据此委派给原生权限引擎。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface TradePermission {
    /**
     * 读取需要校验的业务操作。
     *
     * @return 需要校验的业务操作
     */
    TradeAction value();
}
