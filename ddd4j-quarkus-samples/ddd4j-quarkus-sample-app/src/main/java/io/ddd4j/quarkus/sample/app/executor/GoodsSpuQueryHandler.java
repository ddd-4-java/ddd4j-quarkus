package io.ddd4j.quarkus.sample.app.executor;

import io.ddd4j.core.cqrs.query.QueryHandler;
import io.ddd4j.quarkus.sample.app.TradeService;
import io.ddd4j.quarkus.sample.domain.goods.model.GoodsSpu;
import io.ddd4j.quarkus.sample.domain.goods.query.GoodsSpuQuery;

/**
 * 处理租户内商品查询。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
public final class GoodsSpuQueryHandler implements QueryHandler<GoodsSpuQuery, GoodsSpu> {

    /**
     * 为当前用例绑定应用服务。
     *
     * @param service 处理商品和订单的应用服务
     */
    public GoodsSpuQueryHandler(TradeService service) {
        this.service = service;
    }

    /**
     * 查询商品聚合的应用服务。
     */
    private final TradeService service;

    /**
     * 声明当前查询处理器接受的查询类型。
     *
     * @return 本处理器接受的查询类型
     */
    @Override
    public Class<GoodsSpuQuery> queryType() {
        return GoodsSpuQuery.class;
    }

    /**
     * 处理调用方传入的消息或请求。
     *
     * <p>此实现调用 <code>service.goods(query)</code>。</p>
     *
     * @param query 查询对象
     * @return 实际返回<code>service.goods(query)</code>
     */
    @Override
    public GoodsSpu handle(GoodsSpuQuery query) {
        return service.goods(query);
    }
}
