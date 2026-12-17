package io.ddd4j.quarkus.sample.app.executor;

import io.ddd4j.core.cqrs.query.QueryHandler;
import io.ddd4j.quarkus.sample.app.TradeService;
import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrder;
import io.ddd4j.quarkus.sample.domain.trade.query.TradeOrderQuery;

/**
 * 处理租户内订单查询。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
public final class TradeOrderQueryHandler implements QueryHandler<TradeOrderQuery, TradeOrder> {

    /**
     * 为当前用例绑定应用服务。
     *
     * @param service 处理商品和订单的应用服务
     */
    public TradeOrderQueryHandler(TradeService service) {
        this.service = service;
    }

    /**
     * 查询订单聚合的应用服务。
     */
    private final TradeService service;

    /**
     * 声明当前查询处理器接受的查询类型。
     *
     * @return 本处理器接受的查询类型
     */
    @Override
    public Class<TradeOrderQuery> queryType() {
        return TradeOrderQuery.class;
    }

    /**
     * 处理调用方传入的消息或请求。
     *
     * <p>此实现调用 <code>service.order(query)</code>。</p>
     *
     * @param query 查询对象
     * @return 实际返回<code>service.order(query)</code>
     */
    @Override
    public TradeOrder handle(TradeOrderQuery query) {
        return service.order(query);
    }
}
