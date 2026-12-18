package io.ddd4j.quarkus.sample.domain.message;

import java.math.BigDecimal;
import java.util.UUID;

/** 消息示例使用 UUID 订单编号，状态与金额由订单初始化。 */
public class Order {

    private final String id;
    private final String orderNo;
    private final String buyerId;
    private final String buyerName;
    private OrderStatus status;
    private BigDecimal totalAmount;

    /**
     * 全量构造器（用于从仓储加载聚合）。
     * @param buyerId  买家标识
     * @param buyerName  买家名称
     * @param id  标识
     * @param orderNo  订单编号
     * @param status  状态
     * @param totalAmount  总数金额
     */
    public Order(String id, String orderNo, String buyerId, String buyerName, OrderStatus status, BigDecimal totalAmount) {
        this.id = id;
        this.orderNo = orderNo;
        this.buyerId = buyerId;
        this.buyerName = buyerName;
        this.status = status;
        this.totalAmount = totalAmount;
    }

    /**
     * 静态工厂方法：创建新订单（聚合根的"业务行为入口"）。
     *
     * <p>ID 使用 UUID 自动生成，初始状态为 {@link OrderStatus#CREATED}，
     * 订单金额默认为 {@link BigDecimal#ZERO}，由后续添加 SKU 时累加。
     *
     * @param orderNo   订单编号（业务主键）
     * @param buyerId   买家 ID
     * @param buyerName 买家名称
     * @return 新创建的订单聚合根
     */
    public static Order create(String orderNo, String buyerId, String buyerName) {
        return new Order(
                UUID.randomUUID().toString(),
                orderNo,
                buyerId,
                buyerName,
                OrderStatus.CREATED,
                BigDecimal.ZERO
        );
    }

    /**
     * 标记订单已支付（状态机迁移：CREATED -> PAID）。
     *
     * <p>充血模型：业务行为由聚合根方法承担，不暴露 setter 让外部随意修改。
     */
    public void markPaid() {
        this.status = OrderStatus.PAID;
    }

    /**
     * 获取标识。
     * @return 标识
     */
    public String getId() {
        return id;
    }

    /**
     * 获取订单编号。
     * @return 订单编号
     */
    public String getOrderNo() {
        return orderNo;
    }

    /**
     * 获取买家标识。
     * @return 买家标识
     */
    public String getBuyerId() {
        return buyerId;
    }

    /**
     * 获取买家名称。
     * @return 买家名称
     */
    public String getBuyerName() {
        return buyerName;
    }

    /**
     * 获取状态。
     * @return 状态
     */
    public OrderStatus getStatus() {
        return status;
    }

    /**
     * 获取总数金额。
     * @return 总数金额
     */
    public BigDecimal getTotalAmount() {
        return totalAmount;
    }
}
