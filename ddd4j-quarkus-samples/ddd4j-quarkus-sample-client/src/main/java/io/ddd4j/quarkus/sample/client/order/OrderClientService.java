package io.ddd4j.quarkus.sample.client.order;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Objects;

/**
 * 订单客户端调用接口（对外 API 契约）。
 *
 * <p>客户端模块（Client Module）是分层架构中的接口契约层：
 * 本接口定义了订单服务对外提供的服务能力，由适配层（Adapter）实现，
 * 供前端、网关或其他服务调用。调用方只依赖 {@link OrderClientDTO} 等
 * 客户端契约，不感知应用层、领域层的任何内部实现。</p>
 *
 * <p>分层调用链：{@code Client 契约（本接口）→ Adapter 实现 → ApplicationService → Domain}。</p>
 *
 * <h2>使用示例：</h2>
 * <pre>{@code
 * // 适配层注入实现
 * @Inject
 * OrderClientService orderClientService;
 *
 * // 按 ID 查询订单
 * OrderClientDTO order = orderClientService.getOrderById(1L);
 *
 * // 创建订单
 * OrderClientDTO created = orderClientService.createOrder("ORD202608040001", "buyer-1001", "张三");
 * }</pre>
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
public interface OrderClientService {

    /**
     * 按订单 ID 查询订单。
     *
     * @param id 订单 ID
     * @return 订单客户端 DTO
     * @throws IllegalArgumentException 订单不存在时抛出
     */
    OrderClientDTO getOrderById(Long id);

    /**
     * 创建订单。
     *
     * @param orderNo 订单编号（业务主键，必填）
     * @param buyerId 买家 ID（必填）
     * @param buyerName 买家名称（必填）
     * @return 创建成功后的订单客户端 DTO
     */
    default OrderClientDTO createOrder(String orderNo, String buyerId, String buyerName) {
        Objects.requireNonNull(orderNo, "orderNo must not be null");
        Objects.requireNonNull(buyerId, "buyerId must not be null");
        Objects.requireNonNull(buyerName, "buyerName must not be null");
        return createOrder(new CreateOrderRequest(orderNo, buyerId, buyerName));
    }

    /**
     * 创建订单（请求参数封装版本）。
     *
     * @param request 创建订单请求
     * @return 创建成功后的订单客户端 DTO
     */
    OrderClientDTO createOrder(CreateOrderRequest request);

    /**
     * 创建订单请求（客户端契约，与具体实现解耦）。
     *
     * 组件 orderNo：订单编号
     * 组件 buyerId：买家 ID
     * 组件 buyerName：买家名称
     */
    final static class CreateOrderRequest {

        private static final long serialVersionUID = 0L;

        private final String orderNo;

        private final String buyerId;

        private final String buyerName;

        @JsonCreator()
        CreateOrderRequest(@JsonProperty("orderNo") String orderNo, @JsonProperty("buyerId") String buyerId, @JsonProperty("buyerName") String buyerName) {
            this.orderNo = orderNo;
            this.buyerId = buyerId;
            this.buyerName = buyerName;
        }

        /**
         * 读取创建请求中的订单业务编号。
         *
         * @return 订单业务编号
         */
        @JsonProperty("orderNo")
        public String orderNo() {
            return orderNo;
        }

        /**
         * 读取创建请求中的买家标识。
         *
         * @return 买家标识
         */
        @JsonProperty("buyerId")
        public String buyerId() {
            return buyerId;
        }

        /**
         * 读取创建请求中的买家名称。
         *
         * @return 买家名称
         */
        @JsonProperty("buyerName")
        public String buyerName() {
            return buyerName;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (Objects.isNull(obj) || getClass() != obj.getClass()) {
                return false;
            }
            CreateOrderRequest other = (CreateOrderRequest) obj;
            return Objects.equals(this.orderNo, other.orderNo) && Objects.equals(this.buyerId, other.buyerId) && Objects.equals(this.buyerName, other.buyerName);
        }

        @Override
        public int hashCode() {
            int result = 0;
            result = 31 * result + Objects.hashCode(orderNo);
            result = 31 * result + Objects.hashCode(buyerId);
            result = 31 * result + Objects.hashCode(buyerName);
            return result;
        }

        @Override
        public String toString() {
            return "CreateOrderRequest[orderNo=" + orderNo + ", buyerId=" + buyerId + ", buyerName=" + buyerName + "]";
        }
    }
}
