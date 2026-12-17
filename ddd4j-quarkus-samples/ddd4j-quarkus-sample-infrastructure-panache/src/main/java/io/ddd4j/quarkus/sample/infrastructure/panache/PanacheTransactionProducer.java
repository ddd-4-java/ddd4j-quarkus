package io.ddd4j.quarkus.sample.infrastructure.panache;

import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrder;
import io.ddd4j.quarkus.sample.domain.trade.repository.TradeSession;
import io.ddd4j.quarkus.sample.infrastructure.panache.repository.GoodsSpuRows;
import io.ddd4j.quarkus.sample.infrastructure.panache.repository.TradeOrderRows;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/** 在当前 JTA 事务内绑定行仓储，并向历史记录观察者通知订单写入。 */
@ApplicationScoped
public class PanacheTransactionProducer {

    /** 由 CDI 创建事务生产器。 */
    public PanacheTransactionProducer() {
    }

    @Produces
    @Singleton
    TradeSession.Transactions transactions(GoodsSpuRows goods, TradeOrderRows orders, Event<TradeOrder> written) {
        return PanacheTradeSession.managed(goods, orders, written::fire);
    }
}
