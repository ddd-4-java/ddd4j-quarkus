package io.ddd4j.quarkus.sample.auth.common;

import io.ddd4j.core.auth.AuthPrincipal;
import io.ddd4j.core.util.SubjectKit;
import jakarta.enterprise.context.RequestScoped;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** 两种登录协议均通过当前请求的真实会话查询身份、角色和权限。 */
@TradeSessionRequired
@RequestScoped
@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
public class SessionQueries {

    /** 由 CDI 创建请求实例。 */
    public SessionQueries() {
    }

    /**
     * 查询当前登录状态。
     * @return 匿名状态或当前用户的公开身份字段
     */
    @GET
    @Path("/me")
    public Map<String, Object> me() {
        AuthPrincipal principal = SubjectKit.getPrincipal();
        if (Objects.isNull(principal)) {
            return Map.of("authenticated", false);
        }
        Map<String, Object> result = new HashMap<>();
        result.put("authenticated", true);
        result.put("loginId", principal.getLoginId());
        result.put("userId", principal.getUserId());
        result.put("roleCode", principal.getRoleCode());
        return result;
    }

    /**
     * 权限校验：SubjectKit.hasPermission()
     * @param permission  权限
     * @return 检查权限映射
     */
    @GET
    @Path("/check/permission")
    public Map<String, Object> checkPermission(@QueryParam("permission") String permission) {
        boolean has = SubjectKit.hasPermission(permission);
        return Map.of("permission", permission, "has", has);
    }

    /**
     * 角色校验：SubjectKit.hasRole()
     * @param role  角色
     * @return 检查角色映射
     */
    @GET
    @Path("/check/role")
    public Map<String, Object> checkRole(@QueryParam("role") String role) {
        boolean has = SubjectKit.hasRole(role);
        return Map.of("role", role, "has", has);
    }

    /**
     * 登录状态：SubjectKit.isLogin()
     * @return 状态映射
     */
    @GET
    @Path("/status")
    public Map<String, Object> status() {
        return Map.of("login", SubjectKit.isLogin());
    }

}
