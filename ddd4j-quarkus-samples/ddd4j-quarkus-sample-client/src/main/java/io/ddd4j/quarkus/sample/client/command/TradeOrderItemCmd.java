package io.ddd4j.quarkus.sample.client.command;

import lombok.Data;

/**
 * 一条购买请求，按请求中的顺序生成稳定行号。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Data
public class TradeOrderItemCmd {

    /** 创建请求对象，供宿主绑定业务参数。 */
    public TradeOrderItemCmd() {
    }

    /**
     * 租户内的规格编码。
     */
    private String skuCode;
    /**
     * 购买件数。
     */
    private Long quantity;
}
