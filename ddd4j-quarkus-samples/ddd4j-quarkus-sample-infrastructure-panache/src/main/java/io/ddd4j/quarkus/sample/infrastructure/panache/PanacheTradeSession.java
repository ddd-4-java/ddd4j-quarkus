package io.ddd4j.quarkus.sample.infrastructure.panache;

import io.ddd4j.data.panache.repository.impl.BaseRepositoryImpl;
import io.ddd4j.data.panache.transaction.PanacheTransactions;
import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrder;
import io.ddd4j.quarkus.sample.domain.trade.repository.TradeSession;
import io.ddd4j.quarkus.sample.infrastructure.TradeDatabase;
import io.ddd4j.quarkus.sample.infrastructure.panache.repository.GoodsSpuRows;
import io.ddd4j.quarkus.sample.infrastructure.panache.repository.TradeOrderRows;
import io.ddd4j.quarkus.sample.infrastructure.panache.repository.impl.PanacheGoodsSpuRepositoryImpl;
import io.ddd4j.quarkus.sample.infrastructure.panache.repository.impl.PanacheTradeOrderRepositoryImpl;
import io.quarkus.arc.Arc;

import java.util.function.Consumer;
import java.util.function.Function;
import javax.sql.DataSource;

/**
 * 使用 Quarkus 事务管理器完成交易，返回时 JTA 已提交，应用随后发布事件。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
public final class PanacheTradeSession implements TradeDatabase.Adapter {

    /** 供宿主按所选持久化模块装配交易会话。 */
    public PanacheTradeSession() {
    }

    @Override
    public TradeSession.Transactions transactions(DataSource source) {
        GoodsSpuRows goods = Arc.container().instance(GoodsSpuRows.class).get();
        TradeOrderRows orders = Arc.container().instance(TradeOrderRows.class).get();
        return managed(goods, orders, order -> { });
    }

    /**
     * 在每个 JTA 事务内绑定当前租户的两类仓储。状态观察者与聚合写入共享事务。
     *
     * @param goods 商品行仓储
     * @param orders 订单行仓储
     * @param written 需要写入订单历史时使用的同步回调
     * @return 当前应用的交易入口
     */
    public static TradeSession.Transactions managed(GoodsSpuRows goods, TradeOrderRows orders,
                                                     Consumer<TradeOrder> written) {
        return new TradeSession.Transactions() {
            @Override
            public <T> T execute(String tenant, Function<TradeSession, T> work) {
                return TradeDatabase.execute(tenant, () -> PanacheTransactions.requiringNew(() ->
                        TradeDatabase.inSession(
                                BaseRepositoryImpl.bind(PanacheGoodsSpuRepositoryImpl.class, goods, tenant),
                                BaseRepositoryImpl.bind(PanacheTradeOrderRepositoryImpl.class, orders, tenant)
                                        .onWrite(written), work)));
            }
        };
    }
}
