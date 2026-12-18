package io.ddd4j.quarkus.auth.jwt;

import org.jose4j.jwa.AlgorithmConstraints;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.MalformedClaimException;
import org.jose4j.jwt.consumer.InvalidJwtException;
import org.jose4j.jwt.consumer.JwtConsumer;
import org.jose4j.jwt.consumer.JwtConsumerBuilder;

import java.security.PublicKey;
import java.util.Objects;
import java.util.function.Predicate;

/** 用部署方提供的公钥验证访问令牌。不会根据令牌头下载密钥。 */
public final class JwtVerifier {
    private final JwtConsumer consumer;
    private final Predicate<String> revoked;

    /**
     * 创建只接受 RS256 的验证器。
     * @param key 可信 RSA 公钥
     * @param issuer 签发者
     * @param audience 当前服务的受众
     * @param revoked 查询 jti 是否已撤销
     */
    public JwtVerifier(PublicKey key, String issuer, String audience, Predicate<String> revoked) {
        consumer = new JwtConsumerBuilder()
                .setJwsAlgorithmConstraints(AlgorithmConstraints.ConstraintType.PERMIT,
                        AlgorithmIdentifiers.RSA_USING_SHA256)
                .setVerificationKey(Objects.requireNonNull(key))
                .setExpectedIssuer(true, required(issuer))
                .setExpectedAudience(true, required(audience))
                .setRequireExpirationTime().setRequireSubject().setRequireJwtId().build();
        this.revoked = Objects.requireNonNull(revoked);
    }

    /**
     * 先验签，再读取身份和授权。无效令牌不返回部分身份。
     * @param token 原始紧凑格式 JWS
     * @return 该令牌对应的主体
     * @throws IllegalArgumentException 令牌无效、已过期或已撤销
     */
    public JwtSubject verify(String token) {
        if (Objects.isNull(token) || token.length() > 8192
                || !token.matches("[A-Za-z0-9_-]+[.][A-Za-z0-9_-]+[.][A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Invalid JWT");
        }
        try {
            JwtClaims claims = consumer.processToClaims(token);
            required(claims.getSubject());
            required(claims.getStringClaimValue("tenantId"));
            if (revoked.test(required(claims.getJwtId()))) {
                throw new IllegalArgumentException("Revoked JWT");
            }
            return new JwtSubject(this, claims);
        } catch (InvalidJwtException | MalformedClaimException e) {
            throw new IllegalArgumentException("Invalid JWT");
        }
    }

    private static String required(String value) {
        if (Objects.isNull(value) || value.isBlank()) {
            throw new IllegalArgumentException("Missing JWT field");
        }
        return value;
    }
}
