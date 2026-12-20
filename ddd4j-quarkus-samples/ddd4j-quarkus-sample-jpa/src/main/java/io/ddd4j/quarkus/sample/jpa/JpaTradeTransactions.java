package io.ddd4j.quarkus.sample.jpa;

import io.ddd4j.quarkus.sample.domain.trade.repository.TradeSession;
import io.ddd4j.quarkus.sample.infrastructure.TradeDatabase;
import io.ddd4j.quarkus.sample.infrastructure.jpa.JpaTradeSession;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.persistence.EntityManager;

import java.util.function.Function;
import javax.sql.DataSource;

/** 为每笔交易开启独立 JTA 边界，用容器的实体管理器绑定仓储。 */
@Singleton
public class JpaTradeTransactions implements TradeSession.Transactions {

    private final EntityManager manager;

    /**
     * 初始化专用库，保留当前持久化单元的事务作用域代理。
     *
     * @param source 专用示例数据源
     * @param manager Quarkus 管理的实体管理器
     */
    @Inject
    public JpaTradeTransactions(DataSource source, EntityManager manager) {
        TradeDatabase.initializeSchema(source);
        this.manager = manager;
    }

    @Override
    public <T> T execute(String tenant, Function<TradeSession, T> work) {
        return TradeDatabase.execute(tenant, () -> QuarkusTransaction.requiringNew()
                .call(() -> JpaTradeSession.inSession(manager, tenant, work)));
    }
}
