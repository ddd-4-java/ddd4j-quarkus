package io.ddd4j.quarkus.sample.app.message;

/** 消费者读取的订单事件字段，具体消息类型与序列化格式由各应用保留。 */
public interface OrderCreatedPayload {
    /**
     * 读取订单标识。
     * @return 订单标识
     */
    String getOrderId();

    /**
     * 读取业务单号。
     * @return 业务单号
     */
    String getOrderNo();

    /**
     * 读取买家姓名。
     * @return 买家姓名
     */
    String getBuyerName();

    /**
     * 读取主题。
     * @return 主题
     */
    String getTopic();

    /**
     * 读取路由标签。
     * @return 路由标签
     */
    String getTag();
}
