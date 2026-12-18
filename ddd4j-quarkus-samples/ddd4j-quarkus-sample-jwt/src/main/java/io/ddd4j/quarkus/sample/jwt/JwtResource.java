package io.ddd4j.quarkus.sample.jwt;

import io.ddd4j.core.auth.AuthPrincipal;
import io.ddd4j.core.util.SubjectKit;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.FormParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.jose4j.lang.JoseException;

/** 轻量认证和订单应用共用的身份接口。 */
@Path("/")
@Produces(MediaType.TEXT_PLAIN)
public class JwtResource {
    @Inject
    DemoTokens tokens;

    /** REST 资源构造入口。 */
    public JwtResource() {
    }

    /**
     * 签发五分钟有效的演示令牌。
     * @param user 演示账号
     * @param password 进程启动时设置的演示口令
     * @return 签名令牌
     * @throws JoseException 签发失败
     */
    @POST
    @Path("login")
    public String login(@FormParam("user") String user, @FormParam("password") String password) throws JoseException {
        return tokens.login(user, password);
    }

    /**
     * 读取当前请求身份。
     * @return 已验证的账号
     */
    @GET
    @Path("me")
    @RolesAllowed({"buyer", "operator"})
    public String me() {
        return SubjectKit.getSubject().getPrincipal().getLoginId().toString();
    }

    /** 仅撤销当前令牌。 */
    @POST
    @Path("logout")
    @RolesAllowed({"buyer", "operator"})
    public void logout() {
        AuthPrincipal principal = SubjectKit.getSubject().getPrincipal();
        tokens.revoke((String) principal.getProfile().get("jti"), ((Number) principal.getProfile().get("exp")).longValue());
    }
}
