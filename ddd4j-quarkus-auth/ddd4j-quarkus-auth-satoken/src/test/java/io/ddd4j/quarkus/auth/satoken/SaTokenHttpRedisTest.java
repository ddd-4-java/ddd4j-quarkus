package io.ddd4j.quarkus.auth.satoken;

import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoForRedisson;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import cn.dev33.satoken.json.SaJsonTemplate;
import cn.dev33.satoken.json.SaJsonTemplateForJackson;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.ddd4j.auth.satoken.subject.SaTokenDataAccessAudit;
import io.ddd4j.core.auth.AuthPrincipal;
import io.ddd4j.core.auth.AuthRequest;
import io.ddd4j.core.exception.AuthorizationException;
import io.ddd4j.core.subject.SubjectDataProvider;
import io.ddd4j.core.util.SubjectKit;
import io.ddd4j.data.datascope.DataScopeProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.MediaType;
@QuarkusTest

@EnabledIfSystemProperty(named = "ddd4j.test.redis.port", matches = "[0-9]+")
class SaTokenHttpRedisTest {

    private static final String HEADER = "quarkus-p1-token";
    private static final String REALM = "customer";
    private static final String PREFIX = HEADER + ":" + REALM + ":";
    private static final ObjectMapper JSON = new ObjectMapper();
    @Inject
    RedissonClient redis;

    @Inject
    AuditListener auditListener;

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();


    @TestHTTPResource
    URI baseUri;

    @Test
    void rejectsMissingAndMalformedCredentials() throws Exception {
        expect("GET", "/allowed", null, 401);
        expect("POST", "/refresh", null, 401);
        String invalid = "malformed-test-token";
        HttpResponse<String> rejected = expect("GET", "/allowed", invalid, 401);
        assertThat(rejected.body()).doesNotContain(invalid);
        assertThat(JSON.readTree(rejected.body()).hasNonNull("code")).isTrue();
        assertThat(JSON.readTree(rejected.body()).hasNonNull("msg")).isTrue();
    }

    @Test
    void logsInAuthorizesRenewsAndRevokesUsingRedis() throws Exception {
        String token = JSON.readTree(expect("POST", "/login", null, 200).body()).path("token").asText();
        assertThat(token.split("[.]")).hasSize(3);
        String mapping = PREFIX + "token:" + token;
        String account = PREFIX + "session:42";
        String active = PREFIX + "last-active:" + token;
        String tokenSession = PREFIX + "token-session:" + token;
        List<String> keys = List.of(mapping, account, active, tokenSession);
        assertThat(redis.getBucket(mapping, StringCodec.INSTANCE).get()).isEqualTo("42");
        for (String key : keys) {
            assertThat(redis.getBucket(key).remainTimeToLive()).as(key).isBetween(38_000L, 45_000L);
        }
        assertThat(redis.getBucket(HEADER + ":admin:token:" + token).isExists()).isFalse();
        expect("GET", "/allowed", token, 200);
        expect("GET", "/role", token, 403);
        expect("GET", "/permission", token, 403);
        HttpResponse<String> denied = expect("GET", "/ddd-forbidden", token, 403);
        assertThat(JSON.readTree(denied.body()).hasNonNull("msg")).isTrue();
        expect("GET", "/allowed", null, 401);

        Object lastActive = redis.getBucket(active, StringCodec.INSTANCE).get();
        JsonNode refreshed = JSON.readTree(expect("POST", "/refresh", token, 200).body());
        assertThat(refreshed.path("token").asText()).isEqualTo(token);
        assertThat(redis.getBucket(active, StringCodec.INSTANCE).get()).isEqualTo(lastActive);
        for (String key : keys) {
            assertThat(redis.getBucket(key).remainTimeToLive()).as(key).isBetween(173_000L, 180_000L);
        }

        expect("POST", "/logout", token, 204);
        assertThat(redis.getKeys().countExists(keys.toArray(String[]::new))).isZero();
        expect("GET", "/allowed", token, 401);
        expect("POST", "/refresh", token, 401);
    }

    @Test
    void verifiedDataScopeKeepsSharedAccountSessionsIsolated() throws Exception {
        String one = scopeLogin("t1", "shop");
        String two = scopeLogin("t2", "shop");
        String admin = scopeLogin("t1", "admin");
        assertThat(List.of(one, two, admin)).doesNotHaveDuplicates();
        HttpResponse<String> own = scopeRequest("GET", "/p2/orders/t1/shop/u1", one, Map.of(), 200);
        JsonNode scoped = JSON.readTree(own.body());
        assertThat(scoped.path("scope").asText()).isEqualTo("t1/shop/u1");
        assertThat(scoped.path("verifiedScope").asText()).isEqualTo("t1/shop/u1");
        assertThat(scopeRequest("GET", "/p2/orders/t2/shop/u1", two, Map.of(), 200).body())
                .contains("t2/shop/u1");
        assertThat(scopeRequest("GET", "/p2/orders/t1/admin/u1", admin, Map.of(), 200).body())
                .contains("t1/admin/u1");
        scopeRequest("GET", "/p2/orders/t2/shop/u1", one, Map.of(), 403);
        scopeRequest("GET", "/p2/orders/t1/admin/u1", one, Map.of(), 403);
        scopeRequest("GET", "/p2/orders/t1/shop/u2", one, Map.of(), 403);
        scopeRequest("GET", "/p2/role", one, Map.of(), 403);
        scopeRequest("GET", "/p2/role", admin, Map.of(), 200);
    }

    @Test
    void rejectsForgedScopeHeadersAndRevokedTokens() throws Exception {
        String token = scopeLogin("t1", "shop");
        String key = PREFIX + "token-session:" + token;
        assertThat(redis.getBucket(key).remainTimeToLive()).isPositive();
        String target = "/p2/orders/t1/shop/u1";
        scopeRequest("GET", target, null, Map.of("X-Tenant-Id", "t1"), 401);
        scopeRequest("GET", target, "invalid-scope-token", Map.of("X-Tenant-Id", "t1"), 401);
        String unscoped = scopeLogin("not-assigned", "shop");
        scopeRequest("GET", target, unscoped, Map.of("X-Tenant-Id", "t1"), 403);
        HttpResponse<String> denied = scopeRequest("GET", target + "?note=private-query-canary", token,
                Map.of("X-Tenant-Id", "private-header-canary"), 403);
        assertThat(JSON.readTree(denied.body()).hasNonNull("code")).isTrue();
        assertThat(denied.body()).doesNotContain(token, "private-header-canary", "private-query-canary");
        scopeRequest("GET", "/p2/role", token, Map.of("X-App-Id", "admin"), 403);
        expect("POST", "/logout", token, 204);
        assertThat(redis.getBucket(key).isExists()).isFalse();
        scopeRequest("GET", target, token, Map.of("X-Tenant-Id", "t1"), 401);
    }

    @Test
    void auditContainsOnlyTrustedIdentityAndRequestOutcome() throws Exception {
        String token = scopeLogin("audit-tenant", "shop");
        auditListener.events.clear();
        scopeRequest("GET", "/p2/audit-probe?note=private-query-canary", token,
                Map.of("X-Debug-Note", "private-header-canary"), 200);
        SaTokenDataAccessAudit success = auditListener.events.poll(5, TimeUnit.SECONDS);
        assertThat(success).isNotNull();
        assertThat(success.getStatus()).isEqualTo(200);
        assertThat(success.getMethod()).isEqualTo("GET");
        String json = JSON.writeValueAsString(success);
        assertThat(json).contains("audit-tenant", "shop", "u1")
                .doesNotContain(token, "private-query-canary", "private-profile-canary", "private-header-canary");

        HttpResponse<String> denied = scopeRequest("GET", "/p2/orders/audit-tenant/admin/u1", token, Map.of(), 403);
        assertThat(denied.body()).doesNotContain("private-exception-canary");
        SaTokenDataAccessAudit refused = auditListener.events.poll(5, TimeUnit.SECONDS);
        assertThat(refused).isNotNull();
        assertThat(refused.getStatus()).isEqualTo(403);
        assertThat(refused.getIdentity().getAppId()).isEqualTo("shop");
        assertThat(JSON.writeValueAsString(refused)).doesNotContain(token, "private-exception-canary");
    }

    private String scopeLogin(String tenant, String app) throws Exception {
        HttpResponse<String> response = scopeRequest("POST", "/p2/login/" + tenant + "/" + app, null, Map.of(), 200);
        String token = JSON.readTree(response.body()).path("token").asText();
        if (Boolean.getBoolean("ddd4j.test.satoken.session")) {
            assertThat(token).isNotBlank().doesNotContain(".");
        } else {
            assertThat(token.split("[.]")).hasSize(3);
        }
        return token;
    }

    private HttpResponse<String> expect(String method, String path, String token, int expected) throws Exception {
        return scopeRequest(method, "/p1" + path, token, Map.of(), expected);
    }

    private HttpResponse<String> scopeRequest(String method, String path, String token,
                                              Map<String, String> headers, int expected) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(baseUri.resolve(path))
                .timeout(Duration.ofSeconds(20)).method(method, HttpRequest.BodyPublishers.noBody());
        headers.forEach(request::header);
        if (Objects.nonNull(token)) {
            request.header(HEADER, "Bearer " + token);
        }
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s", method, path).isEqualTo(expected);
        return response;
    }

    private static Map<String, String> scopedLogin(String tenant, String app) {
        AuthPrincipal principal = new AuthPrincipal().setLoginId("p2-shared").setUserId("u1").setAppId(app);
        if (!"not-assigned".equals(tenant)) {
            principal.getProfile().put("tenant_id", tenant);
        }
        principal.getProfile().put("internal-note", "private-profile-canary");
        return Map.of("token", SubjectKit.login(AuthRequest.of("p2-shared").setPrincipal(principal)));
    }

    private static Map<String, String> readOrder(DataScopeProvider scope, String tenant, String app, String user) {
        if (!scope.hasPermissions("tenant", tenant) || !scope.hasPermissions("application", app)
                || !scope.hasPermissions("user", user)) {
            throw new AuthorizationException("private-exception-canary");
        }
        AuthPrincipal verified = SubjectKit.getPrincipalByToken(StpUtil.getTokenValue());
        return Map.of("scope", scopeOf(SubjectKit.getPrincipal()), "verifiedScope", scopeOf(verified));
    }

    private static String scopeOf(AuthPrincipal principal) {
        return principal.getProfile().get("tenant_id") + "/" + principal.getAppId() + "/" + principal.getUserId();
    }

    private static Map<String, String> login() {
        AuthRequest request = AuthRequest.of("42").setTimeout(45)
                .setPrincipal(new AuthPrincipal().setLoginId("42").setUserId("tester"));
        request.getSessionConfig().setCreateTokenSessionNow(true);
        return Map.of("token", SubjectKit.getSubject().login(request));
    }


    @Blocking
    @Path("/p1")
    @jakarta.ws.rs.Produces(MediaType.APPLICATION_JSON)
    public static class Endpoints {

        @POST
        @Path("/login")
        public Map<String, String> signIn() {
            return login();
        }

        @GET
        @Path("/allowed")
        @SaCheckPermission("orders:read")
        @SaCheckRole("reader")
        public Map<String, Boolean> allowed() {
            return Map.of("allowed", true);
        }

        @GET
        @Path("/role")
        @SaCheckRole("manager")
        public Map<String, Boolean> restrictedRole() {
            return Map.of("allowed", true);
        }

        @GET
        @Path("/permission")
        @SaCheckPermission("orders:delete")
        public Map<String, Boolean> restrictedPermission() {
            return Map.of("allowed", true);
        }

        @GET
        @Path("/ddd-forbidden")
        @SaCheckLogin
        public void dddForbidden() {
            throw new AuthorizationException("test domain authorization");
        }

        @POST
        @Path("/refresh")
        public Map<String, String> refresh() {
            return Map.of("token", SubjectKit.refresh());
        }

        @POST
        @Path("/logout")
        @SaCheckLogin
        public void logout() {
            SubjectKit.logout();
        }
    }

    @Blocking
    @Path("/p2")
    @jakarta.ws.rs.Produces(MediaType.APPLICATION_JSON)
    public static class ScopedEndpoints {

        @Inject
        DataScopeProvider scope;

        @POST
        @Path("/login/{tenant}/{app}")
        public Map<String, String> login(@PathParam("tenant") String tenant, @PathParam("app") String app) {
            return scopedLogin(tenant, app);
        }

        @GET
        @Path("/orders/{tenant}/{app}/{user}")
        @SaCheckLogin
        public Map<String, String> orders(@PathParam("tenant") String tenant, @PathParam("app") String app,
                                         @PathParam("user") String user) {
            return readOrder(scope, tenant, app, user);
        }

        @GET
        @Path("/audit-probe")
        @SaCheckLogin
        public Map<String, Boolean> auditProbe() {
            return Map.of("allowed", true);
        }

        @GET
        @Path("/role")
        @SaCheckRole("scoped-admin")
        public Map<String, Boolean> role() {
            return Map.of("allowed", true);
        }
    }

    @Singleton
    static class AuditListener {
        final LinkedBlockingQueue<SaTokenDataAccessAudit> events = new LinkedBlockingQueue<>();

        void observe(@Observes SaTokenDataAccessAudit event) {
            events.add(event);
        }
    }

    @ApplicationScoped
    static class RedisComponents {

        @Produces
        @Singleton
        RedissonClient redis() {
            Config config = new Config();
            config.useSingleServer().setAddress("redis://127.0.0.1:" + Integer.getInteger("ddd4j.test.redis.port"));
            return Redisson.create(config);
        }

        void close(@Disposes RedissonClient client) {
            client.shutdown();
        }

        @Produces
        @Singleton
        SaTokenDao redisDao(Instance<RedissonClient> client) {
            if (Objects.isNull(Integer.getInteger("ddd4j.test.redis.port"))) {
                return new SaTokenDaoDefaultImpl();
            }
            return new SaTokenDaoForRedisson(client.get());
        }

        @Produces
        @Singleton
        SaJsonTemplate redisJson() {
            return new SaJsonTemplateForJackson();
        }

        @Produces
        @Singleton
        SaTokenConfig nativeConfig() {
            return new SaTokenConfig().setTokenPrefix("Bearer").setIsReadCookie(false).setIsPrint(false);
        }
    }

    @ApplicationScoped
    static class Permissions implements SubjectDataProvider {

        @Override
        public List<String> getRoleList(AuthPrincipal principal) {
            if ("admin".equals(principal.getAppId())) {
                return List.of("scoped-admin");
            }
            return "tester".equals(principal.getUserId()) ? List.of("reader") : List.of();
        }

        @Override
        public List<String> getPermissionList(AuthPrincipal principal) {
            return "tester".equals(principal.getUserId()) ? List.of("orders:read") : List.of();
        }
    }
}
