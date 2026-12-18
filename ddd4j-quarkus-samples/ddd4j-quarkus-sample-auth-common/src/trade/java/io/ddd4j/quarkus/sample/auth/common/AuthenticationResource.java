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
import jakarta.ws.rs.core.Response;

import java.util.Map;
import java.util.Objects;

/** 使用样例账号换取后端会话。认证结果只返回令牌及非敏感的成员信息。 */
@TradeSessionRequired
@RequestScoped
@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
public class AuthenticationResource {

    /** 由 CDI 创建并注入当前宿主的依赖。 */
    public AuthenticationResource() {
    }

    @Inject
    TradeMembers members;

    @Inject
    TradeLogin backend;

    /**
     * 验证账号并签发会话。
     *
     * @param body 含用户名和口令的请求
     * @return 令牌及成员信息或未认证响应
     */
    @POST
    @Path("/login")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response login(Map<String, String> body) {
        if (Objects.isNull(body) || !members.matches(body.get("username"), body.get("password"))) {
            return Response.status(Response.Status.UNAUTHORIZED).entity(Map.of("error", "登录失败")).build();
        }
        String name = body.get("username");
        AuthPrincipal principal = new AuthPrincipal().setLoginId(name).setUserId(name).setRoleCode(members.role(name));
        AuthRequest request = AuthRequest.of(name).setTimeout(1800);
        request.setPrincipal(principal);
        String token = backend.login(request, body.get("password"));
        return Response.ok(Map.of("token", token, "tenantId", TradeMembers.TENANT,
                "role", members.role(name))).header("Cache-Control", "no-store").build();
    }

    /**
     * 注销当前会话。
     *
     * @return 无正文的响应
     */
    @POST
    @Path("/logout")
    public Response logout() {
        if (SubjectKit.isLogin()) {
            SubjectKit.logout();
        }
        return Response.noContent().build();
    }
}
