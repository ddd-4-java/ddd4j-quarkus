package io.ddd4j.quarkus.sample.app.projection;

import lombok.Value;

/**
 * 查询已经构建的交易视图。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Value
public class ProjectedTradeOrderQuery {

    /**
     * 按租户和订单号查询已构建的读模型。
     *
     * @param tenantId 当前租户标识
     * @param orderNo 租户内唯一的订单号
     */
    public ProjectedTradeOrderQuery(String tenantId, String orderNo) {
        this.tenantId = tenantId;
        this.orderNo = orderNo;
    }

    /**
     * 业务所属租户标识。
     */
    String tenantId;
    /**
     * 租户内唯一的业务订单号。
     */
    String orderNo;
}
