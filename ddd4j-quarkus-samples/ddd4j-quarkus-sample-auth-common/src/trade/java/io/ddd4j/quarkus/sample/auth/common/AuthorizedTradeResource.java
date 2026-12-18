package io.ddd4j.quarkus.sample.auth.common;

import io.ddd4j.core.auth.AuthPrincipal;
import io.ddd4j.core.util.SubjectKit;
import io.ddd4j.quarkus.sample.adapter.http.endpoint.TradeApi;
import io.ddd4j.quarkus.sample.adapter.http.jaxrs.TradeResource;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

import java.util.Map;
import java.util.Objects;

/** 在共享端点派发命令前验证会话、租户成员和行为权限，未知行为默认拒绝。 */
@TradeSessionRequired
@Singleton
@Path("/orders/trade")
public class AuthorizedTradeResource extends TradeResource {

    private static final Map<String, String> PERMISSIONS = Map.of("GET", TradeMembers.READ,
            "POST", TradeMembers.WRITE, "PUT", TradeMembers.WRITE,
            "DELETE", TradeMembers.WRITE, "CANCEL", TradeMembers.CANCEL);

    @Inject
    HttpHeaders headers;

    @Inject
    TradeMembers members;

    /**
     * 为交易接口增加会话和成员校验。
     *
     * @param api 已绑定当前宿主事务的交易端口
     */
    @Inject
    public AuthorizedTradeResource(TradeApi api) {
        super(api);
    }

    @Override
    protected void authorize(String action) {
        if (!SubjectKit.isLogin()) {
            throw new WebApplicationException(Response.Status.UNAUTHORIZED);
        }
        AuthPrincipal principal = SubjectKit.getPrincipal();
        String permission = PERMISSIONS.get(action);
        if (Objects.isNull(principal) || Objects.isNull(permission)
                || !TradeMembers.TENANT.equals(headers.getHeaderString("X-Tenant-Id"))
                || !members.permissions(String.valueOf(principal.getLoginId())).contains(permission)
                || !SubjectKit.hasPermission(permission)) {
            throw new ForbiddenException();
        }
    }
}
