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

    /**
     * 控制是否采用框架会话配置。
     *
     * @return 是否启用 Ddd4j 会话配置
     */
    @WithDefault("false")
    boolean enabled();

    /**
     * 控制 REST 方法上的注解鉴权。
     *
     * @return 是否检查 REST 端点上的 Sa-Token 注解
     */
    @WithDefault("false")
    boolean annotationInterceptorEnabled();

    /**
     * 控制令牌与数据访问上下文的关联。
     *
     * @return 是否启用令牌级数据身份和访问审计
     */
    @WithDefault("false")
    boolean dataContextEnabled();

    /**
     * 隔离不同应用的会话存储。
     *
     * @return Token 和 Redis 键的命名空间
     */
    Optional<String> tokenNamespace();

    /**
     * 选择处理登录请求的账号体系。
     *
     * @return 默认账号体系名称
     */
    Optional<String> loginType();

    /**
     * 设置令牌的最长生命周期。
     *
     * @return Token 的有效期秒数
     */
    OptionalLong tokenTtlSeconds();

    /**
     * 设置会话的空闲过期时间。
     *
     * @return Token 允许不活跃的秒数
     */
    OptionalLong activeTimeoutSeconds();

    /**
     * 选择会话或令牌认证策略。
     *
     * @return 认证模式
     */
    Optional<SaTokenAuthenticationMode> authenticationMode();

    /**
     * 为 JWT 模式提供签名材料。
     *
     * @return JWT 签名密钥
     */
    Optional<String> jwtSecretKey();

    /**
     * 指定允许签发令牌的主体。
     *
     * @return JWT 签发方
     */
    Optional<String> jwtIssuer();

    /**
     * 指定接收令牌的应用。
     *
     * @return JWT 受众
     */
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
