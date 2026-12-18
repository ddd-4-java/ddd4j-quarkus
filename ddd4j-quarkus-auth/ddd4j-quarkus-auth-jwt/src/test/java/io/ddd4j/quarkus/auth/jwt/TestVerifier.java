package io.ddd4j.quarkus.auth.jwt;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

@Singleton
class TestVerifier {
    @Produces
    @Singleton
    JwtVerifier verifier() {
        return new JwtVerifier(JwtSubjectTest.KEYS.getPublic(), "issuer", "orders", id -> false);
    }
}
