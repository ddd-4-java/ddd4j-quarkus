package io.ddd4j.quarkus.sample.infrastructure.panache.entity;

import io.ddd4j.data.panache.entity.TenantAwareEntity;
import io.ddd4j.quarkus.sample.infrastructure.TradeRows;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * Panache 映射 trade_order_item，沿用数据库生成的主键。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Entity
@Table(name = "trade_order_item", uniqueConstraints = @UniqueConstraint(
        name = "uk_trade_order_item_line", columnNames = {"tenant_id", "order_id", "line_no"}))
@Getter
@Setter
public class TradeOrderItemEntity extends TenantAwareEntity implements TradeRows.TradeOrderItemRow {

    /** 供持久化框架创建空行，随后由行映射填充字段。 */
    public TradeOrderItemEntity() {
    }

    /**
     * 订单明细主键。
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    /**
     * 所属本地交易订单主键。
     */
    @Column(name = "order_id", nullable = false)
    private Long orderId;

    /**
     * 订单内稳定行号，从1开始；重复同步复用原行号。
     */
    @Column(name = "line_no", nullable = false)
    private Integer lineNo;

    /**
     * 经确认的本地规格主键；目录未匹配时允许为空。
     */
    @Column(name = "sku_id")
    private Long skuId;

    /**
     * 购买时的商品名称，未知为空。
     */
    @Column(name = "product_name_snapshot", length = 256)
    private String productNameSnapshot;

    /**
     * 购买时的规格名称，未知为空。
     */
    @Column(name = "sku_name_snapshot", length = 256)
    private String skuNameSnapshot;

    /**
     * 该行购买数量，未知为空。
     */
    @Column(name = "quantity")
    private Long quantity;

    /**
     * 订单确认的商品单价，人民币分；未知为空。
     */
    @Column(name = "unit_price_cent")
    private Long unitPriceCent;

    /**
     * 当前应用身份只来自可信请求作用域，不接受请求体中的审计字段。
     */
    @PrePersist
    protected void assignCreator() {
        createdBy = TradeRows.operatorId();
    }
}
