package io.ddd4j.quarkus.auth.jwt;

import io.ddd4j.core.auth.AuthPrincipal;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;
import org.junit.jupiter.api.Test;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.GeneralSecurityException;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class JwtSubjectTest {
    static final KeyPair KEYS = keys();
    private final JwtVerifier verifier = new JwtVerifier(KEYS.getPublic(), "issuer", "orders", id -> false);

    static KeyPair keys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static String sign(Consumer<JwtClaims> change) throws Exception {
        JwtClaims claims = new JwtClaims();
        claims.setIssuer("issuer");
        claims.setAudience("orders");
        claims.setSubject("user-1001");
        claims.setGeneratedJwtId();
        claims.setExpirationTimeMinutesInTheFuture(5);
        claims.setStringClaim("tenantId", "tenant-A");
        claims.setStringListClaim("groups", "admin", "operator");
        claims.setStringListClaim("permissions", "read");
        change.accept(claims);
        JsonWebSignature signature = new JsonWebSignature();
        signature.setKey(KEYS.getPrivate());
        signature.setAlgorithmHeaderValue("RS256");
        signature.setPayload(claims.toJson());
        return signature.getCompactSerialization();
    }

    @Test
    void principalUsesSignedSubjectAndTenant() throws Exception {
        String token = sign(c -> c.setStringClaim("upn", "name"));
        JwtSubject subject = verifier.verify(token);
        AuthPrincipal principal = subject.getPrincipal();
        assertTrue(principal.isVerify());
        assertSame(principal, subject.getPrincipal());
        assertEquals("user-1001", principal.getLoginId());
        assertEquals("user-1001", principal.getUserId());
        assertEquals("tenant-A", principal.getProfile().get("tenantId"));
        assertEquals("name", principal.getProfile().get("upn"));
        assertTrue(subject.isAuthenticated("user-1001"));
        assertFalse(subject.isAuthenticated("other"));
        assertNull(subject.getPrincipalByLoginId("other"));
        assertSame(principal, subject.getPrincipalByLoginId("user-1001"));
        assertEquals("second", subject.verify(sign(c -> c.setSubject("second"))).getLoginId());
        assertThrows(IllegalArgumentException.class, () -> subject.getPrincipalByToken("bad"));
    }

    @Test
    void rolesAndPermissionsAreBoundToTheCurrentSubject() throws Exception {
        JwtSubject subject = verifier.verify(sign(c -> {}));
        assertTrue(subject.hasRole("admin"));
        assertTrue(subject.hasRole("operator"));
        assertFalse(subject.hasRole("guest"));
        assertTrue(subject.hasAnyRole("guest", "admin"));
        assertFalse(subject.hasAllRole("admin", "guest"));
        assertFalse(subject.hasRole("other", "admin"));
        assertTrue(subject.isPermitted("read"));
        assertFalse(subject.isPermitted("other", "read"));
        assertArrayEquals(new boolean[]{true, false}, subject.isPermitted(new String[]{"read", "write"}));
        assertArrayEquals(new boolean[]{false}, subject.hasRoles("other", new String[]{"admin"}));
    }

    @Test
    void missingTokenNeverCreatesVerifiedIdentity() {
        JwtSubject subject = JwtSubject.anonymous();
        assertNull(subject.getPrincipal().getLoginId());
        assertFalse(subject.getPrincipal().isVerify());
        assertFalse(subject.isAuthenticated());
        assertFalse(subject.hasRole("admin"));
        assertFalse(subject.isDisabled("u"));
        assertFalse(subject.isRemembered());
    }

    @Test
    void rejectsInvalidTokens() throws Exception {
        String valid = sign(c -> {});
        for (String token : new String[]{valid + "x", "e30.e30.", sign(c -> c.setIssuer("wrong")),
                sign(c -> c.setAudience("wrong")), sign(c -> c.setExpirationTimeMinutesInTheFuture(-1)),
                sign(c -> c.setNotBeforeMinutesInThePast(-5)), sign(c -> c.unsetClaim("exp")),
                sign(c -> c.unsetClaim("tenantId")), sign(c -> c.setSubject(" "))}) {
            assertThrows(IllegalArgumentException.class, () -> verifier.verify(token));
        }
        assertThrows(IllegalArgumentException.class,
                () -> new JwtVerifier(keys().getPublic(), "issuer", "orders", id -> false).verify(valid));
        assertThrows(IllegalArgumentException.class,
                () -> new JwtVerifier(KEYS.getPublic(), "issuer", "orders", id -> true).verify(valid));
    }

    @Test
    void statefulOperationsRemainUnsupported() {
        JwtSubject subject = JwtSubject.anonymous();
        assertThrows(UnsupportedOperationException.class, () -> subject.login(null));
        assertThrows(UnsupportedOperationException.class, subject::logout);
        assertThrows(UnsupportedOperationException.class, () -> subject.kickout("u"));
        assertThrows(UnsupportedOperationException.class, subject::refresh);
        assertThrows(UnsupportedOperationException.class, () -> subject.disable("u", 60));
        assertThrows(UnsupportedOperationException.class, () -> subject.untieDisable("u"));
    }
}
