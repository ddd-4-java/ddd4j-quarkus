package io.ddd4j.quarkus.auth.satoken;

import io.ddd4j.auth.satoken.config.SaTokenAuthenticationMode;
import io.ddd4j.auth.satoken.config.SaTokenSecurityProperties;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.util.Optional;
import java.util.OptionalLong;

/**
 * 将 Quarkus 配置映射到 Ddd4j 的会话安全契约。
 */
@ConfigMapping(prefix = "ddd4j.auth.satoken")
public interface SaTokenQuarkusMapping {

    /** @return 是否启用 Ddd4j 会话配置 */
    @WithDefault("false")
    boolean enabled();

    /** @return 是否检查 REST 端点上的 Sa-Token 注解 */
    @WithDefault("false")
    boolean annotationInterceptorEnabled();

    /** @return Token 和 Redis 键的命名空间 */
    Optional<String> tokenNamespace();

    /** @return 默认账号体系名称 */
    Optional<String> loginType();

    /** @return Token 的有效期秒数 */
    OptionalLong tokenTtlSeconds();

    /** @return Token 允许不活跃的秒数 */
    OptionalLong activeTimeoutSeconds();

    /** @return 认证模式 */
    Optional<SaTokenAuthenticationMode> authenticationMode();

    /** @return JWT 签名密钥 */
    Optional<String> jwtSecretKey();

    /** @return JWT 签发方 */
    Optional<String> jwtIssuer();

    /** @return JWT 受众 */
    Optional<String> jwtAudience();

    /**
     * 构建启用后的安全配置，未声明的选项继承 Ddd4j 内核默认值。
     *
     * @return 会话安全配置
     */
    default SaTokenSecurityProperties securityProperties() {
        SaTokenSecurityProperties properties = new SaTokenSecurityProperties();
        tokenNamespace().ifPresent(properties::setTokenNamespace);
        loginType().ifPresent(properties::setLoginType);
        tokenTtlSeconds().ifPresent(properties::setTokenTtlSeconds);
        activeTimeoutSeconds().ifPresent(properties::setActiveTimeoutSeconds);
        authenticationMode().ifPresent(properties::setAuthenticationMode);
        jwtSecretKey().ifPresent(properties::setJwtSecretKey);
        jwtIssuer().ifPresent(properties::setJwtIssuer);
        jwtAudience().ifPresent(properties::setJwtAudience);
        return properties;
    }
}
