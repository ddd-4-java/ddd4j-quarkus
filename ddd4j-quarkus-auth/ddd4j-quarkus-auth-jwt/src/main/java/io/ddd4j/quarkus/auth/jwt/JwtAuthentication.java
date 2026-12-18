package io.ddd4j.quarkus.auth.jwt;

import io.quarkus.security.AuthenticationFailedException;
import io.quarkus.security.identity.IdentityProviderManager;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.quarkus.vertx.http.runtime.security.ChallengeData;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.smallrye.mutiny.Uni;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;

/** 统一 Bearer 入口，角色注解和 SubjectKit 使用同一份签名声明。 */
@ApplicationScoped
public class JwtAuthentication implements HttpAuthenticationMechanism {
    private final JwtVerifier verifier;

    /**
     * 创建 HTTP 认证机制。
     * @param verifier 应用的验证策略
     */
    @Inject
    public JwtAuthentication(JwtVerifier verifier) {
        this.verifier = verifier;
    }

    @Override
    public Uni<SecurityIdentity> authenticate(RoutingContext context, IdentityProviderManager manager) {
        List<String> headers = context.request().headers().getAll("Authorization");
        if (headers.isEmpty()) {
            return Uni.createFrom().nullItem();
        }
        if (headers.size() != 1 || !headers.get(0).regionMatches(true, 0, "Bearer ", 0, 7)) {
            return denied();
        }
        try {
            JwtSubject subject = verifier.verify(headers.get(0).substring(7));
            for (String name : List.of("site", "tenantId", "X-Tenant-Id")) {
                for (String value : context.request().headers().getAll(name)) {
                    if (!value.equals(subject.getPrincipal().getProfile().get("tenantId"))) {
                        return denied();
                    }
                }
            }
            String user = subject.getPrincipal().getLoginId().toString();
            return Uni.createFrom().item(QuarkusSecurityIdentity.builder().setPrincipal(() -> user)
                    .addRoles(subject.roles()).addAttribute(JwtSubject.class.getName(), subject).build());
        } catch (IllegalArgumentException invalid) {
            return denied();
        }
    }

    private Uni<SecurityIdentity> denied() {
        return Uni.createFrom().failure(new AuthenticationFailedException());
    }

    @Override
    public Uni<ChallengeData> getChallenge(RoutingContext context) {
        return Uni.createFrom().item(new ChallengeData(401, "WWW-Authenticate", "Bearer"));
    }
}
