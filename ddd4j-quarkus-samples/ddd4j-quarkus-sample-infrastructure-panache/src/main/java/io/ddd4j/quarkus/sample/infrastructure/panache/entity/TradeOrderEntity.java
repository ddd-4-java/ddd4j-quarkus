package io.ddd4j.quarkus.sample.infrastructure.panache.entity;

import io.ddd4j.data.panache.entity.TenantAwareEntity;
import io.ddd4j.quarkus.sample.infrastructure.TradeRows;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.hibernate.annotations.SQLRestriction;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Panache 映射 trade_order，沿用数据库生成的主键。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@Entity
@Table(name = "trade_order", uniqueConstraints = @UniqueConstraint(
        name = "uk_trade_order_no", columnNames = {"tenant_id", "order_no"}))
@Getter
@Setter
public class TradeOrderEntity extends TenantAwareEntity implements TradeRows.TradeOrderRow {

    /** 供持久化框架创建空行，随后由行映射填充字段。 */
    public TradeOrderEntity() {
    }

    /**
     * 交易订单主键。
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    /**
     * 租户内稳定业务订单号，推送及补查共用。
     */
    @Column(name = "order_no", nullable = false, length = 64)
    private String orderNo;

    /**
     * 业务交易形态，如团购 GROUP_BUY 或预付 PREPAY；未确认时为空。
     */
    @Column(name = "order_kind", length = 24)
    private String orderKind;

    /**
     * 约定履约方式，如凭券使用 VOUCHER、到店自提 PICKUP 或预约 RESERVATION；未确认时为空。
     */
    @Column(name = "fulfillment_mode", length = 24)
    private String fulfillmentMode;

    /**
     * 已确认的本地下单门店ID。
     */
    @Column(name = "shop_id", nullable = false)
    private Long shopId;

    /**
     * 已确认的本地买家ID。
     */
    @Column(name = "buyer_id")
    private Long buyerId;

    /**
     * 交易生命周期：CREATED 已创建，AWAITING_PAYMENT 待支付，CONFIRMED 已成立，CANCELLED 已取消，CLOSED 已关闭；未知为空。
     */
    @Column(name = "order_state", nullable = false, length = 20)
    private String orderState;

    /**
     * 履约结果：PENDING 待履约，PARTIAL 部分完成，FULFILLED 全部完成，EXPIRED 已过期；未知为空。
     */
    @Column(name = "fulfillment_state", nullable = false, length = 16)
    private String fulfillmentState;

    /**
     * 最近已确认的退款处理状态：NONE 无退款，PROCESSING 处理中，SUCCEEDED 成功，FAILED 失败；未知为空。
     */
    @Column(name = "refund_state", nullable = false, length = 16)
    private String refundState;

    /**
     * 业务下单时间，UTC；未知为空。
     */
    @Column(name = "placed_time")
    private LocalDateTime placedTime;

    /**
     * 支付成功时间，UTC；未知为空。
     */
    @Column(name = "paid_time")
    private LocalDateTime paidTime;

    /**
     * 整单优惠前金额，人民币分；未知为空。
     */
    @Column(name = "gross_amount_cent", nullable = false)
    private Long grossAmountCent;

    /**
     * 商家承担的优惠金额，人民币分；未知为空。
     */
    @Column(name = "merchant_discount_cent")
    private Long merchantDiscountCent;

    /**
     * 买家实际支付金额，人民币分；未知为空，不扣减后续退款。
     */
    @Column(name = "paid_amount_cent")
    private Long paidAmountCent;

    /**
     * 首次确认请求的 SHA-256 摘要。
     */
    @Column(name = "payment_key_hash", length = 64)
    private String paymentKeyHash;

    /**
     * 首次确认操作人。
     */
    @Column(name = "payment_confirmed_by")
    private Long paymentConfirmedBy;

    /**
     * 首次确认时的更新审计时间。
     */
    @Column(name = "payment_confirmed_time")
    private LocalDateTime paymentConfirmedTime;

    /**
     * 数据库复合外键保证父子同租户。分页后按父查询一次装入活动子项。
     */
    @OneToMany(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", insertable = false, updatable = false)
    @Fetch(FetchMode.SUBSELECT)
    @SQLRestriction("deleted = 0")
    @OrderBy("lineNo ASC")
    private List<TradeOrderItemEntity> items;

    /**
     * 当前应用身份只来自可信请求作用域，不接受请求体中的审计字段。
     */
    @PrePersist
    protected void assignCreator() {
        createdBy = TradeRows.operatorId();
    }

    /**
     * 在已有的更新时间回调之外记录操作人。
     */
    @PreUpdate
    protected void assignEditor() {
        updatedBy = TradeRows.operatorId();
    }
}
