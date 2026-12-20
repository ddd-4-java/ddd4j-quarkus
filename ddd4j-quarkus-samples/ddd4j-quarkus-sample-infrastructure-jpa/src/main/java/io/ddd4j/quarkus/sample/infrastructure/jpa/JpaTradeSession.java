package io.ddd4j.quarkus.sample.infrastructure.jpa;

import io.ddd4j.data.jpa.repository.JpaAggregateRepository;
import io.ddd4j.data.jpa.repository.impl.BaseRepositoryImpl;
import io.ddd4j.quarkus.sample.domain.trade.repository.TradeSession;
import io.ddd4j.quarkus.sample.infrastructure.TradeDatabase;
import io.ddd4j.quarkus.sample.infrastructure.jpa.entity.GoodsSkuEntity;
import io.ddd4j.quarkus.sample.infrastructure.jpa.entity.GoodsSpuEntity;
import io.ddd4j.quarkus.sample.infrastructure.jpa.entity.TradeOrderEntity;
import io.ddd4j.quarkus.sample.infrastructure.jpa.entity.TradeOrderItemEntity;
import io.ddd4j.quarkus.sample.infrastructure.jpa.repository.impl.JpaGoodsSpuRepositoryImpl;
import io.ddd4j.quarkus.sample.infrastructure.jpa.repository.impl.JpaTradeOrderRepositoryImpl;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.cfg.Configuration;

import java.util.function.Function;
import javax.sql.DataSource;

/**
 * 资源本地 JPA 入口。每个应用持有自己的工厂，每次业务操作独占一个实体管理器。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
public final class JpaTradeSession implements TradeDatabase.Adapter {

    /** 供宿主按所选持久化模块装配交易会话。 */
    public JpaTradeSession() {
    }

    /**
     * 将两个仓储绑定到同一事务的实体管理器和租户，退出后恢复外层作用域。
     * 事务的开启与提交由调用方持有，兼容资源本地事务与容器管理的 JTA。
     *
     * @param manager 当前事务的实体管理器
     * @param tenant 当前租户
     * @param work 交易用例
     * @param <T> 返回类型
     * @return 用例执行结果
     */
    public static <T> T inSession(EntityManager manager, String tenant, Function<TradeSession, T> work) {
        return TradeDatabase.inSession(
                BaseRepositoryImpl.bind(JpaGoodsSpuRepositoryImpl.class, manager, tenant),
                BaseRepositoryImpl.bind(JpaTradeOrderRepositoryImpl.class, manager, tenant), work);
    }

    @Override
    public TradeSession.Transactions transactions(DataSource source) {
        Configuration configuration = new Configuration();
        configuration.getProperties().put(AvailableSettings.JAKARTA_NON_JTA_DATASOURCE, source);
        configuration.addAnnotatedClass(GoodsSpuEntity.class).addAnnotatedClass(GoodsSkuEntity.class)
                .addAnnotatedClass(TradeOrderEntity.class).addAnnotatedClass(TradeOrderItemEntity.class);
        EntityManagerFactory factory = configuration.buildSessionFactory();
        return new TradeSession.Transactions() {
            @Override
            public <T> T execute(String tenant, Function<TradeSession, T> work) {
                return TradeDatabase.execute(tenant, () -> {
                    try (EntityManager manager = factory.createEntityManager()) {
                        return JpaAggregateRepository.executeIndependent(manager, "订单需要独立的提交边界",
                                () -> inSession(manager, tenant, work));
                    }
                });
            }

            @Override
            public void close() {
                factory.close();
            }
        };
    }
}
