package io.ddd4j.quarkus.sample.mybatisplus;

import io.ddd4j.core.ddd.event.DomainEventPublisher;
import io.ddd4j.quarkus.sample.adapter.http.jaxrs.TradeResource;
import io.ddd4j.quarkus.sample.bootstrap.TradeRuntime;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.Path;

import javax.sql.DataSource;

/** MyBatis-Plus 交易应用。仓储通过本模块唯一的 TradeDatabase.Adapter 服务声明装配。 */
@Startup
@Singleton
@Path("/api")
public class MybatisPlusTradeResource extends TradeResource {

    /**
     * 初始化专用示例库。REST 同步方法在工作线程上使用 MyBatis-Plus 本地事务。
     *
     * @param source Quarkus 管理的连接池
     * @param events 提交后发布的领域事件
     */
    @Inject
    public MybatisPlusTradeResource(DataSource source, DomainEventPublisher events) {
        super(TradeRuntime.start(source, events));
    }

    /** 关闭应用持有的交易会话，连接池由 Quarkus 释放。 */
    @PreDestroy
    void shutdown() {
        closeTrade();
    }
}
