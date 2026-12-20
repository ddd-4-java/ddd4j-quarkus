package io.ddd4j.quarkus.sample.domain.trade.query;

import io.ddd4j.core.cqrs.query.Query;
import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrder;
import lombok.EqualsAndHashCode;
import lombok.Value;

/**
 * 按租户和订单号查询交易快照。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@Value
@EqualsAndHashCode(callSuper = false)
public class TradeOrderQuery extends Query<TradeOrder> {

    /**
     * 按租户和订单号定位一笔交易。
     *
     * @param tenantId 当前租户标识
     * @param orderNo 租户内唯一的订单号
     */
    public TradeOrderQuery(String tenantId, String orderNo) {
        this.tenantId = tenantId;
        this.orderNo = orderNo;
    }

    /**
     * 租户编号。
     */
    String tenantId;
    /**
     * 租户内订单编号。
     */
    String orderNo;
}
