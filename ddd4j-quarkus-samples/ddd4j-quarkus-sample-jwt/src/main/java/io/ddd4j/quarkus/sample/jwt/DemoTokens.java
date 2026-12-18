package io.ddd4j.quarkus.sample.jwt;

import io.ddd4j.quarkus.auth.jwt.JwtVerifier;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.Config;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.lang.JoseException;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 单进程演示签发方。生产环境使用外部密钥管理与共享撤销存储。 */
@Singleton
class DemoTokens {
    private static final String ISSUER = "sample";
    private static final String AUDIENCE = "orders";
    private final Map<String, Long> revoked = new ConcurrentHashMap<>();
    private final KeyPair keys;

    @Inject
    Config config;

    DemoTokens() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = generator.generateKeyPair();
    }

    @Produces
    @Singleton
    JwtVerifier verifier() {
        return new JwtVerifier(keys.getPublic(), ISSUER, AUDIENCE, revoked::containsKey);
    }

    void revoke(String id, long expiry) {
        long now = Instant.now().getEpochSecond();
        revoked.values().removeIf(time -> time < now);
        revoked.put(id, expiry);
    }

    String login(String user, String supplied) throws JoseException {
        if (Objects.isNull(user) || !Set.of("alice", "bob", "carol", "mallory").contains(user)
                || Objects.isNull(supplied)) {
            throw new NotAuthorizedException("Bearer");
        }
        String password = config.getOptionalValue("demo.password." + user, String.class).orElse("");
        if (password.isBlank()
                || !MessageDigest.isEqual(password.getBytes(StandardCharsets.UTF_8),
                        supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new NotAuthorizedException("Bearer");
        }
        JwtClaims claims = new JwtClaims();
        claims.setIssuer(ISSUER);
        claims.setAudience(AUDIENCE);
        claims.setSubject(user);
        claims.setIssuedAtToNow();
        claims.setExpirationTimeMinutesInTheFuture(5);
        claims.setGeneratedJwtId();
        claims.setStringClaim("tenantId", user.equals("mallory") ? "south" : "north");
        claims.setStringListClaim("groups", user.equals("bob") ? "operator" : "buyer");
        claims.setStringListClaim("permissions", user.equals("bob") ? "ship" : "pay");
        JsonWebSignature signature = new JsonWebSignature();
        signature.setAlgorithmHeaderValue("RS256");
        signature.setKey(keys.getPrivate());
        signature.setPayload(claims.toJson());
        return signature.getCompactSerialization();
    }
}
