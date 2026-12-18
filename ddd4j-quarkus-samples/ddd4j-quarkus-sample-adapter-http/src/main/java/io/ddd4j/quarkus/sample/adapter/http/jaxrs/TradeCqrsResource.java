package io.ddd4j.quarkus.sample.adapter.http.jaxrs;

import io.ddd4j.quarkus.sample.adapter.http.endpoint.TradeCqrs;
import io.ddd4j.quarkus.sample.adapter.http.response.Reply;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * JAX-RS 的商品交易 CQRS 入口。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
public abstract class TradeCqrsResource extends TradeResource {
    /**
     * CQRS 示例的 HTTP 操作入口。
     */
    private final TradeCqrs trade;

    /**
     * 绑定交易与投影的 HTTP 路由。
     *
     * @param trade 商品交易 CQRS 入口
     */
    protected TradeCqrsResource(TradeCqrs trade) {
        super(trade);
        this.trade = trade;
    }

    /**
     * 按已提交的订单快照重建读模型。
     *
     * @param tenant 租户编号
     * @param code   租户内业务编号
     * @return 业务操作响应
     */
    @POST
    @Path("/projections/orders/{code}")
    public Response project(@HeaderParam("X-Tenant-Id") String tenant, @PathParam("code") String code) {
        Reply result = trade.project(tenant, code);
        return Response.status(result.getStatus()).type(MediaType.APPLICATION_JSON).entity(result.getPayload()).build();
    }
}
