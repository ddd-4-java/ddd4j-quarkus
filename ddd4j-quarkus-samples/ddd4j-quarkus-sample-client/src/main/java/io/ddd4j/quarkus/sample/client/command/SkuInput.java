package io.ddd4j.quarkus.sample.client.command;

import lombok.Data;

/**
 * 新规格只接收业务编码、名称和分值报价。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Data
public class SkuInput {

    /** 创建请求对象，供宿主绑定业务参数。 */
    public SkuInput() {
    }

    private String skuCode;
    private String skuName;
    private Long salePriceCent;
}
