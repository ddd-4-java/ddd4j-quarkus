package io.ddd4j.quarkus.auth.jwt;

import io.ddd4j.core.auth.AuthPrincipal;
import io.ddd4j.core.auth.AuthRequest;
import io.ddd4j.core.subject.Subject;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.MalformedClaimException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 每次请求独享的主体。授权只依赖签名声明，匿名主体不能通过身份校验。 */
public class JwtSubject implements Subject {
    private final JwtVerifier verifier;
    private final AuthPrincipal principal = new AuthPrincipal();
    private final Set<String> roles;
    private final Set<String> permissions;
    private final String subject;

    private JwtSubject() {
        verifier = null;
        subject = null;
        roles = Set.of();
        permissions = Set.of();
        principal.setVerify(false);
    }

    static JwtSubject anonymous() {
        return new JwtSubject();
    }

    JwtSubject(JwtVerifier verifier, JwtClaims claims) throws MalformedClaimException {
        this.verifier = verifier;
        subject = claims.getSubject();
        roles = strings(claims, "groups");
        permissions = strings(claims, "permissions");
        principal.setLoginId(subject);
        principal.setUserId(subject);
        principal.setUserType(claims.getStringClaimValue("userType"));
        principal.setPerms(permissions);
        List<AuthPrincipal.RolePair> pairs = new ArrayList<>();
        for (String role : roles) {
            AuthPrincipal.RolePair pair = new AuthPrincipal.RolePair();
            pair.setRoleCode(role);
            pair.setRoleId(role);
            pair.setRoleName(role);
            pair.setVerify(true);
            pairs.add(pair);
        }
        principal.setRoles(pairs);
        principal.getProfile().putAll(claims.getClaimsMap());
        principal.setVerify(true);
    }

    private static Set<String> strings(JwtClaims claims, String key) throws MalformedClaimException {
        if (!claims.hasClaim(key)) {
            return Set.of();
        }
        List<String> values = claims.getStringListClaimValue(key);
        if (Objects.isNull(values) || values.stream().anyMatch(v -> Objects.isNull(v) || v.isBlank())) {
            throw new IllegalArgumentException("Invalid JWT array");
        }
        return Set.copyOf(values);
    }

    Set<String> roles() {
        return roles;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends AuthPrincipal> T getPrincipal() {
        return (T) principal;
    }

    @Override
    public <T extends AuthPrincipal> T getPrincipalByLoginId(Object loginId) {
        return isAuthenticated(loginId) ? getPrincipal() : null;
    }

    @Override
    public <T extends AuthPrincipal> T getPrincipalByToken(String tokenValue) {
        return verify(tokenValue);
    }

    @Override
    public boolean isPermitted(String permission) {
        return Objects.nonNull(permission) && permissions.contains(permission);
    }

    @Override
    public boolean isPermitted(Object loginId, String permission) {
        return isAuthenticated(loginId) && isPermitted(permission);
    }

    @Override
    public boolean[] isPermitted(String... permissions) {
        boolean[] results = new boolean[permissions.length];
        for (int i = 0; i < permissions.length; i++) {
            results[i] = isPermitted(permissions[i]);
        }
        return results;
    }

    @Override
    public boolean[] isPermitted(Object loginId, String... permissions) {
        return isAuthenticated(loginId) ? isPermitted(permissions) : new boolean[permissions.length];
    }

    @Override
    public boolean isPermittedAny(String... permissions) {
        for (String p : permissions) {
            if (isPermitted(p)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isPermittedAny(Object loginId, String... permissions) {
        return isAuthenticated(loginId) && isPermittedAny(permissions);
    }

    @Override
    public boolean isPermittedAll(String... permissions) {
        for (String p : permissions) {
            if (!isPermitted(p)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean isPermittedAll(Object loginId, String... permissions) {
        return isAuthenticated(loginId) && isPermittedAll(permissions);
    }

    @Override
    public boolean hasRole(String roleIdentifier) {
        return Objects.nonNull(roleIdentifier) && roles.contains(roleIdentifier);
    }

    @Override
    public boolean hasRole(Object loginId, String roleIdentifier) {
        return isAuthenticated(loginId) && hasRole(roleIdentifier);
    }

    @Override
    public boolean[] hasRoles(String... roleIdentifiers) {
        boolean[] results = new boolean[roleIdentifiers.length];
        for (int i = 0; i < roleIdentifiers.length; i++) {
            results[i] = hasRole(roleIdentifiers[i]);
        }
        return results;
    }

    @Override
    public boolean[] hasRoles(Object loginId, String... roleIdentifiers) {
        return isAuthenticated(loginId) ? hasRoles(roleIdentifiers) : new boolean[roleIdentifiers.length];
    }

    @Override
    public boolean hasAnyRole(String... roleIdentifiers) {
        for (String r : roleIdentifiers) {
            if (hasRole(r)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hasAnyRole(Object loginId, String... roleIdentifiers) {
        return isAuthenticated(loginId) && hasAnyRole(roleIdentifiers);
    }

    @Override
    public boolean hasAllRole(String... roleIdentifiers) {
        for (String r : roleIdentifiers) {
            if (!hasRole(r)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean hasAllRole(Object loginId, String... roleIdentifiers) {
        return isAuthenticated(loginId) && hasAllRole(roleIdentifiers);
    }

    @Override
    public boolean isAuthenticated() {
        return Objects.nonNull(subject);
    }

    @Override
    public boolean isAuthenticated(Object loginId) {
        return isAuthenticated() && subject.equals(loginId);
    }

    @Override
    public boolean isRemembered() {
        // JWT 无 remember-me 概念
        return false;
    }

    @Override
    public boolean isTrustDeviceId(String deviceId) {
        return false;
    }

    @Override
    public boolean isTrustDeviceId(Object userId, String deviceId) {
        return false;
    }

    // ==================== 会话生命周期（无状态 JWT 不支持，抛 UnsupportedOperationException）====================

    @Override
    public String login(AuthRequest request) {
        throw new UnsupportedOperationException(
                "JwtSubject is stateless; issue a new JWT at the auth endpoint instead of calling login()");
    }

    @Override
    public void logout() {
        throw new UnsupportedOperationException(
                "JwtSubject is stateless; shorten JWT TTL or maintain a blacklist to implement logout()");
    }

    @Override
    public void logout(Object loginId) {
        logout();
    }

    @Override
    public void kickout(Object loginId) {
        throw new UnsupportedOperationException(
                "JwtSubject is stateless; use a token blacklist to implement kickout()");
    }

    @Override
    public String refresh() {
        throw new UnsupportedOperationException(
                "JwtSubject is stateless; issue a new JWT with extended TTL to implement refresh()");
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends AuthPrincipal> T verify(String token) {
        if (Objects.isNull(verifier)) {
            throw new IllegalStateException("No verifier in anonymous context");
        }
        return verifier.verify(token).getPrincipal();
    }

    @Override
    public void disable(Object loginId, long timeout) {
        throw new UnsupportedOperationException(
                "JwtSubject is stateless; use a token blacklist or short TTL to implement disable()");
    }

    @Override
    public boolean isDisabled(Object loginId) {
        // 无状态：无封禁存储，返回 false（业务可自行查询黑名单）
        return false;
    }

    @Override
    public void untieDisable(Object loginId) {
        throw new UnsupportedOperationException(
                "JwtSubject is stateless; remove from token blacklist to implement untieDisable()");
    }
}
