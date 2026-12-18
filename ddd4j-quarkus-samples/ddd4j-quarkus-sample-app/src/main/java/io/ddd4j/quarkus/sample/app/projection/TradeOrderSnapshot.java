package io.ddd4j.quarkus.sample.app.projection;

import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrder;
import lombok.Value;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 对外查询的不可变成交快照。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Value
public class TradeOrderSnapshot {

    /** 创建请求对象，供宿主绑定业务参数。 */
    private TradeOrderSnapshot(Long id, String tenantId, String orderNo, String orderKind,
            String fulfillmentMode, Long shopId, Long buyerId, String orderState, String fulfillmentState,
            String refundState, LocalDateTime placedTime, LocalDateTime paidTime, Long grossAmountCent,
            Long merchantDiscountCent, Long paidAmountCent, Long createdBy, LocalDateTime createdTime,
            Long updatedBy, LocalDateTime updatedTime, Integer deleted, List<TradeOrderItemSnapshot> items) {
        this.id = id;
        this.tenantId = tenantId;
        this.orderNo = orderNo;
        this.orderKind = orderKind;
        this.fulfillmentMode = fulfillmentMode;
        this.shopId = shopId;
        this.buyerId = buyerId;
        this.orderState = orderState;
        this.fulfillmentState = fulfillmentState;
        this.refundState = refundState;
        this.placedTime = placedTime;
        this.paidTime = paidTime;
        this.grossAmountCent = grossAmountCent;
        this.merchantDiscountCent = merchantDiscountCent;
        this.paidAmountCent = paidAmountCent;
        this.createdBy = createdBy;
        this.createdTime = createdTime;
        this.updatedBy = updatedBy;
        this.updatedTime = updatedTime;
        this.deleted = deleted;
        this.items = items;
    }

    /**
     * 持久化记录主键。
     */
    Long id;
    /**
     * 业务所属租户标识。
     */
    String tenantId;
    /**
     * 租户内唯一的业务订单号。
     */
    String orderNo;
    /**
     * 订单业务类型。
     */
    String orderKind;
    /**
     * 订单约定的履约方式。
     */
    String fulfillmentMode;
    /**
     * 交易或商品适用的门店标识。
     */
    Long shopId;
    /**
     * 购买方标识。
     */
    Long buyerId;
    /**
     * 订单当前的交易状态。
     */
    String orderState;
    /**
     * 订单当前的履约状态。
     */
    String fulfillmentState;
    /**
     * 订单当前的退款状态。
     */
    String refundState;
    /**
     * 下单时间，按 UTC 保存。
     */
    LocalDateTime placedTime;
    /**
     * 支付确认时间，按 UTC 保存。
     */
    LocalDateTime paidTime;
    /**
     * 优惠前的订单总额，单位为人民币分。
     */
    Long grossAmountCent;
    /**
     * 商家承担的订单优惠金额，单位为人民币分。
     */
    Long merchantDiscountCent;
    /**
     * 已确认的实付金额，单位为人民币分。
     */
    Long paidAmountCent;
    /**
     * 创建操作者标识。
     */
    Long createdBy;
    /**
     * 记录创建时间，按 UTC 保存。
     */
    LocalDateTime createdTime;
    /**
     * 最近一次更新的操作者标识。
     */
    Long updatedBy;
    /**
     * 最近一次更新时间，按 UTC 保存。
     */
    LocalDateTime updatedTime;
    /**
     * 逻辑删除标记，0 表示有效，1 表示已删除。
     */
    Integer deleted;
    /**
     * 下单时保留的商品明细快照。
     */
    List<TradeOrderItemSnapshot> items;

    /**
     * 将已提交订单及其成交明细复制到订单投影。
     *
     * @param value 已提交的订单聚合
     * @return 包含成交明细的订单快照
     */
    static TradeOrderSnapshot from(TradeOrder value) {
        return new TradeOrderSnapshot(
                value.getId(), value.getTenantId(), value.getOrderNo(),
                value.getOrderKind(), value.getFulfillmentMode(), value.getShopId(),
                value.getBuyerId(), value.getOrderState(), value.getFulfillmentState(),
                value.getRefundState(), value.getPlacedTime(), value.getPaidTime(),
                value.getGrossAmountCent(), value.getMerchantDiscountCent(), value.getPaidAmountCent(),
                value.getCreatedBy(), value.getCreatedTime(), value.getUpdatedBy(),
                value.getUpdatedTime(), value.getDeleted(), value.getItems().stream().map(TradeOrderItemSnapshot::from).toList());
    }
}
