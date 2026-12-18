package io.ddd4j.quarkus.data.datascope;

import io.ddd4j.auth.satoken.subject.SaTokenDataIdentity;
import io.ddd4j.data.datascope.DataScopeProvider;
import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * ddd4j-quarkus 数据权限 CDI 生产者。
 *
 * <p>通过 CDI {@code @Produces} 暴露 DataScopeProvider 到 Quarkus 容器，
 * 替代 Spring Boot 的 auto-config。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 */
public class Ddd4jDataScopeCdiProducer {

    @ConfigProperty(name = "ddd4j.auth.satoken.data-context-enabled", defaultValue = "false")
    boolean dataContextEnabled;

    /**
     * 无参构造函数。
     */
    public Ddd4jDataScopeCdiProducer() {
    }

    /**
     * 数据作用域Provider。
     * @return 数据作用域Provider
     */
    @Produces
    @DefaultBean
    @ApplicationScoped
    public DataScopeProvider dataScopeProvider() {
        return dataContextEnabled ? SaTokenDataIdentity::permits : DataScopeProvider.nonNullAllowed();
    }

}
