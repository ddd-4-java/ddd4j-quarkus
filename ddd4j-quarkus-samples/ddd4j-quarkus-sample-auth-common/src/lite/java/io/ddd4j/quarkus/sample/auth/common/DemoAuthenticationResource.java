package io.ddd4j.quarkus.sample.auth.common;

import io.ddd4j.core.auth.AuthPrincipal;
import io.ddd4j.core.auth.AuthRequest;
import io.ddd4j.core.util.SubjectKit;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.HashMap;
import java.util.Map;

/** 本机轻量演示假定上游已经确认用户身份。交易应用不编译此入口。 */
@TradeSessionRequired
@RequestScoped
@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
public class DemoAuthenticationResource {

    @Inject
    DemoMembers members;

    @Inject
    TradeLogin backend;

    /** 由 CDI 创建请求实例。 */
    public DemoAuthenticationResource() {
    }

    /**
     * 为已验证的演示身份创建会话。
     * @param userId 已由上游确认的用户标识
     * @return 轻量会话令牌和演示身份
     */
    @Consumes(MediaType.TEXT_PLAIN)
    @POST
    @Path("/login")
    public Map<String, Object> login(String userId) {
        AuthPrincipal principal = new AuthPrincipal()
                .setLoginId(userId)
                .setUserId(userId)
                .setRoleCode("user");

        AuthRequest request = AuthRequest.of(userId).setTimeout(7200);
        request.setPrincipal(principal);
        String token = backend.login(request, members.credential(userId).orElse(""));

        Map<String, Object> result = new HashMap<>();
        result.put("token", token);
        result.put("principal", principal);
        return result;
    }

    /**
     * 登出：SubjectKit.logout()
     * @return 方法返回结果
     */
    @POST
    @Path("/logout")
    public Map<String, Object> logout() {
        SubjectKit.logout();
        return Map.of("success", true);
    }
}
