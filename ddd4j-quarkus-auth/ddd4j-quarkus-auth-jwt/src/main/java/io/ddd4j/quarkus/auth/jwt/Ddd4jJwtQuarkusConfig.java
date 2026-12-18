package io.ddd4j.quarkus.auth.jwt;

import io.ddd4j.core.subject.SubjectProvider;
import io.ddd4j.core.util.SubjectKit;
import io.quarkus.arc.DefaultBean;
import io.quarkus.arc.Unremovable;
import io.quarkus.runtime.Startup;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.RequestScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.Config;
import java.security.KeyFactory;
import java.security.GeneralSecurityException;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Objects;

/** 将 Quarkus 已验证身份绑定到请求内的 DDD4J 主体。 */
@ApplicationScoped
public class Ddd4jJwtQuarkusConfig {
    /** CDI 构造入口。 */
    public Ddd4jJwtQuarkusConfig() {
    }

    /**
     * 注册请求级主体的访问入口。
     * @return 共享的无状态提供器
     */
    @Produces
    @Singleton
    @Startup
    public SubjectProvider subjectProvider() {
        SubjectProvider provider = new JwtSubjectProvider();
        SubjectKit.register(provider);
        return provider;
    }

    /**
     * 应用可以提供自定义验证器，接入密钥管理和撤销服务。
     * @param config 服务端配置
     * @return 固定公钥的验证器
     * @throws GeneralSecurityException 非法公钥
     */
    @Produces
    @Singleton
    @DefaultBean
    public JwtVerifier verifier(Config config) throws GeneralSecurityException {
        byte[] key = Base64.getDecoder().decode(config.getValue("ddd4j.jwt.public-key", String.class));
        return new JwtVerifier(KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(key)),
                config.getValue("ddd4j.jwt.issuer", String.class),
                config.getValue("ddd4j.jwt.audience", String.class), id -> false);
    }

    /**
     * 公开端点无令牌时返回未认证主体。
     * @param identity 当前请求的 Quarkus 身份
     * @return 当前请求的主体
     */
    @Produces
    @Unremovable
    @RequestScoped
    public JwtSubject jwtSubject(SecurityIdentity identity) {
        JwtSubject subject = identity.getAttribute(JwtSubject.class.getName());
        return Objects.isNull(subject) ? JwtSubject.anonymous() : subject;
    }
}
