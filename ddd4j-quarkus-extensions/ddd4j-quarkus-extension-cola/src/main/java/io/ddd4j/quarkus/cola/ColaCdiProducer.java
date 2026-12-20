package io.ddd4j.quarkus.cola;

import io.ddd4j.quarkus.cola.exception.ColaExceptionHandler;
import io.ddd4j.quarkus.cola.exception.ColaSysExceptionHandler;
import io.ddd4j.quarkus.cola.handler.Ddd4jResponseHandler;
import io.quarkus.arc.DefaultBean;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * COLA 架构组件 Quarkus CDI Producer（替代 boot 版的 {@code ColaAutoConfiguration}）。
 *
 * <p>当 classpath 存在 COLA 核心类时自动激活（构建期条件），提供：
 * <ul>
 *   <li>{@link Ddd4jResponseHandler} — 让 catchlog 的 ResponseHandler 输出 ddd4j 的
 *       {@code R} 格式（对应 boot 版注册方式）</li>
 *   <li>{@link ColaExceptionHandler} — COLA {@code BizException} 到 {@code R}
 *       的 JAX-RS {@code ExceptionMapper} 转换</li>
 *   <li>{@link ColaSysExceptionHandler} — COLA {@code SysException} 到 {@code R}
 *       的 JAX-RS {@code ExceptionMapper} 转换（HTTP 500）</li>
 * </ul>
 *
 * <p>配置项（{@code application.properties} / {@code application.yml}）：
 * <pre>
 * ddd4j:
 *   cola:
 *     enabled: true  # 默认开启，设为 false 可关闭 COLA 集成
 * </pre>
 *
 * <p>与 boot 版差异：boot 依赖 COLA starter 的 Spring Boot AutoConfiguration +
 * {@code ComponentScan} 激活 COLA 组件（Extension/CatchLog/StateMachine/DomainFactory）；
 * Quarkus 版不加载 Spring 自动配置，本模块只装配 ddd4j 风格的响应与异常处理 Bean，
 * COLA 核心组件由业务项目按 Quarkus 方式（CDI/手动装配）启用。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@ApplicationScoped
@IfBuildProperty(name = "ddd4j.cola.enabled", stringValue = "true", enableIfMissing = true)
public class ColaCdiProducer {

    /**
     * 无参构造函数。
     */
    public ColaCdiProducer() {
    }

    /**
     * 注册 ddd4j 风格的 COLA ResponseHandler。
     *
     * <p>按方法声明的返回类型输出 {@code R} 或原生 COLA 响应。
     *
     * @return Ddd4jResponseHandler 实例
     */
    @Produces
    @Singleton
    public Ddd4jResponseHandler ddd4jResponseHandler() {
        return new Ddd4jResponseHandler();
    }

    /**
     * 未安装 REST 扩展时提供业务异常映射器，REST 宿主优先使用自动发现的 Provider。
     *
     * @return ColaExceptionHandler 实例
     */
    @Produces
    @Singleton
    @DefaultBean
    public ColaExceptionHandler colaExceptionHandler() {
        return new ColaExceptionHandler();
    }

    /**
     * 未安装 REST 扩展时提供系统异常映射器，REST 宿主优先使用自动发现的 Provider。
     *
     * @return ColaSysExceptionHandler 实例
     */
    @Produces
    @Singleton
    @DefaultBean
    public ColaSysExceptionHandler colaSysExceptionHandler() {
        return new ColaSysExceptionHandler();
    }
}
