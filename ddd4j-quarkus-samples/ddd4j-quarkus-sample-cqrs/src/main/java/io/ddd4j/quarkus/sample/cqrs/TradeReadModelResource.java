package io.ddd4j.quarkus.sample.cqrs;

import io.ddd4j.core.cqrs.command.DefaultCommandBus;
import io.ddd4j.quarkus.sample.adapter.http.endpoint.TradeApi;
import io.ddd4j.quarkus.sample.adapter.http.jaxrs.TradeCqrsResource;
import io.ddd4j.quarkus.sample.bootstrap.TradeRuntime;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import java.util.List;

/** 单例持有进程内订单投影。管理列表查询当前状态，单笔订单查询只读取已重建的快照。 */
@Path("/orders/trade")
@Singleton
public class TradeReadModelResource extends TradeCqrsResource {

    @Inject
    OrderHistory history;

    /**
     * 组装命令总线和进程内订单视图。
     *
     * @param api 已绑定当前宿主事务的交易端口
     */
    @Inject
    public TradeReadModelResource(TradeApi api) {
        super(TradeRuntime.cqrs(api, new DefaultCommandBus(List.of(api.executor()))));
    }

    /**
     * 读取按版本排序的状态变更。
     *
     * @param tenant 当前租户
     * @param code 订单号
     * @return 该订单的状态版本
     */
    @GET
    @Path("/orders/{code}/history")
    public List<OrderHistory.Revision> history(@HeaderParam("X-Tenant-Id") String tenant, @PathParam("code") String code) {
        return history.read(tenant, code);
    }
}
