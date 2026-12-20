package io.ddd4j.quarkus.sample.client.command;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 商品变更输入。各操作只读取自身允许修改的字段，不绑定实体。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@Data
public class UpdateGoodsCmd {

    /** 创建请求对象，供宿主绑定业务参数。 */
    public UpdateGoodsCmd() {
    }

    private String spuName;
    private Boolean onSale;
    private List<SkuInput> skus;
    private Map<String, Long> prices;
}
