package io.ddd4j.quarkus.sample.cqrs;

import io.ddd4j.core.cqrs.eventstore.EventStore;
import io.ddd4j.core.cqrs.eventstore.StoredAggregateId;
import io.ddd4j.core.cqrs.eventstore.StoredEvent;
import io.ddd4j.core.cqrs.eventstore.jackson.EventPayloadSerializer;
import io.ddd4j.core.ddd.event.DomainEvent;
import io.ddd4j.core.ddd.event.StringEntityId;
import io.ddd4j.kit.lang.StrKit;
import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrder;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.Value;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.util.List;

/** 记录订单状态变化。状态流与订单主表同事务，查询投影单独按需重建。 */
@ApplicationScoped
public class OrderHistory {

    /** 由 CDI 创建并注入当前宿主的依赖。 */
    public OrderHistory() {
    }

    private static final String TYPE = "TradeOrder";

    @Inject
    EventStore store;

    @Produces
    EventPayloadSerializer serializer() {
        return new EventPayloadSerializer(JsonMapper.builder().findAndAddModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build());
    }

    /** 聚合仓储持有行锁时同步执行。重试没有发生状态变化时不会写入新版本。 */
    @Transactional(Transactional.TxType.MANDATORY)
    void append(@Observes TradeOrder written) {
        StoredAggregateId id = id(written.getTenantId(), written.getOrderNo());
        List<StoredEvent> previous = store.read(TYPE, id);
        long version = previous.isEmpty() ? 0L : previous.get(previous.size() - 1).version();
        store.append(TYPE, id, List.of(new OrderStateChanged(id, written)), version);
    }

    /**
     * 从持久化事件恢复订单各版本的业务状态。
     *
     * @param tenant 当前租户
     * @param orderNo 订单号
     * @return 版本从小到大排列的事件快照
     */
    @Transactional
    public List<Revision> read(String tenant, String orderNo) {
        if (StrKit.isBlank(tenant) || tenant.length() > 32 || orderNo.length() > 64) {
            throw new BadRequestException();
        }
        List<StoredEvent> stream = store.read(TYPE, id(tenant, orderNo));
        if (stream.isEmpty()) {
            throw new NotFoundException();
        }
        return stream.stream().map(Revision::new).toList();
    }

    private StoredAggregateId id(String tenant, String number) {
        // 长度前缀可区分租户或订单号本身含有冒号的情形。
        return new StoredAggregateId(TYPE + ":" + tenant.length() + ":" + tenant + number);
    }

    /** 事件负载只保存回放状态所需的字段。 */
    @Getter
    @Setter
    @NoArgsConstructor
    public static final class OrderStateChanged extends DomainEvent<StringEntityId> {
        private static final long serialVersionUID = 1L;
        /** 版本生成时的订单状态。 */
        private String orderState;
        /** 版本生成时的履约状态。 */
        private String fulfillmentState;
        /** 版本生成时的退款状态。 */
        private String refundState;
        /** 已确认的支付金额，单位分。 */
        private Long paidAmountCent;

        OrderStateChanged(StoredAggregateId id, TradeOrder order) {
            super(id.asString());
            orderState = order.getOrderState();
            fulfillmentState = order.getFulfillmentState();
            refundState = order.getRefundState();
            paidAmountCent = order.getPaidAmountCent();
        }
    }

    /** 隐藏持久化事件的类型名、消息标识和内部元数据。 */
    @Value
    public static class Revision {
        long version;
        String orderState;
        String fulfillmentState;
        String refundState;
        Long paidAmountCent;

        Revision(StoredEvent stored) {
            OrderStateChanged event = (OrderStateChanged) stored.payload();
            version = stored.version();
            orderState = event.getOrderState();
            fulfillmentState = event.getFulfillmentState();
            refundState = event.getRefundState();
            paidAmountCent = event.getPaidAmountCent();
        }
    }
}
