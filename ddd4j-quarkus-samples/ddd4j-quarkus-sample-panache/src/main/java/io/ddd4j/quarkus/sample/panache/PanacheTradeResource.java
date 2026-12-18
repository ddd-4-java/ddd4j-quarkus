package io.ddd4j.quarkus.sample.panache;

import io.ddd4j.quarkus.sample.adapter.http.endpoint.TradeApi;
import io.ddd4j.quarkus.sample.adapter.http.jaxrs.TradeResource;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.Path;

/** 普通宿主直接查询当前租户已提交的商品和订单。 */
@Singleton
@Path("/api")
public class PanacheTradeResource extends TradeResource {

    /**
     * 装配普通商品交易接口。
     *
     * @param api 已绑定当前宿主事务的交易端口
     */
    @Inject
    public PanacheTradeResource(TradeApi api) {
        super(api);
    }
}
