package io.ddd4j.quarkus.sample.domain;

import io.ddd4j.quarkus.sample.app.TradeService;

/**
 * 故意依赖应用服务的领域类，用于验证 COLA 规则能够拒绝反向依赖。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
public interface InvalidDomainDependency {
    /**
     * 暴露应用服务类型，使编译后的类保留违规依赖。
     *
     * @return 领域层不应引用的应用服务
     */
    TradeService service();
}
