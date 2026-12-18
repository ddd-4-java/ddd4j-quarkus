package io.ddd4j.quarkus.sample.jpa;

import io.ddd4j.core.ddd.event.DomainEventPublisher;
import io.ddd4j.quarkus.sample.adapter.http.jaxrs.TradeResource;
import io.ddd4j.quarkus.sample.bootstrap.TradeRuntime;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.Path;

/** 通过容器管理的 EntityManager 执行商品与订单交易。 */
@Startup
@Singleton
@Path("/api")
public class JpaTradeResource extends TradeResource {

    /**
     * 在启动时装配共享用例和 JPA 交易边界。
     *
     * @param transactions 当前应用的 JTA 事务实现
     * @param events 提交后发布的领域事件
     */
    @Inject
    public JpaTradeResource(JpaTradeTransactions transactions, DomainEventPublisher events) {
        super(TradeRuntime.assemble(transactions, events));
    }

    /** 结束交易运行时，容器负责释放持久化单元和连接池。 */
    @PreDestroy
    void shutdown() {
        closeTrade();
    }
}
