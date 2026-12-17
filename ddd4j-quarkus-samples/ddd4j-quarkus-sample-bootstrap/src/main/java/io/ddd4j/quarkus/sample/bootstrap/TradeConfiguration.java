package io.ddd4j.quarkus.sample.bootstrap;

import io.ddd4j.core.ddd.event.DomainEventPublisher;
import io.ddd4j.mq.delivery.MQOutboxStore;
import io.ddd4j.mq.integration.OutboxIntegrationEventWriter;
import io.ddd4j.quarkus.sample.adapter.http.endpoint.TradeApi;
import io.ddd4j.quarkus.sample.app.TradeService;
import io.ddd4j.quarkus.sample.app.integration.TradeOrderIntegrationEventMapper;
import io.ddd4j.quarkus.sample.domain.trade.repository.TradeSession;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;

/** 下单时原子记录集成事件。领域事件在交易事务提交后通过 CDI 发布。 */
@ApplicationScoped
public class TradeConfiguration {

    /** 由 CDI 创建并注入当前宿主的依赖。 */
    public TradeConfiguration() {
    }

    void close(@Disposes TradeApi api) {
        api.close();
    }

    @Produces
    @Singleton
    TradeApi trade(TradeSession.Transactions transactions, DomainEventPublisher events,
                   MQOutboxStore outbox) {
        // MQ 3.0.x 的信封使用 Jackson 3，Quarkus REST 保持平台托管的 Jackson 2。
        JsonMapper json = JsonMapper.builder().findAndAddModules().build();
        TradeService service = new TradeService(transactions, events, Clock.systemUTC(),
                new OutboxIntegrationEventWriter(outbox, json),
                new TradeOrderIntegrationEventMapper(json), "trade.orders");
        return TradeRuntime.fromService(service);
    }
}
