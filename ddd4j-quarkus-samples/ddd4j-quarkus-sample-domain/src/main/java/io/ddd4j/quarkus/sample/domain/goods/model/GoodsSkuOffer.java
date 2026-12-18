package io.ddd4j.quarkus.sample.domain.goods.model;

import io.ddd4j.core.ddd.model.ValueObject;
import lombok.Value;

/**
 * 门店可购买的目录规格及成交依据。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Value
public class GoodsSkuOffer implements ValueObject {

    /**
     * 创建供下单使用的商品报价。
     *
     * @param skuId 成交规格标识
     * @param spuName 商品名称
     * @param skuName 规格名称
     * @param salePriceCent 销售单价，单位为分
     */
    public GoodsSkuOffer(Long skuId, String spuName, String skuName, Long salePriceCent) {
        this.skuId = skuId;
        this.spuName = spuName;
        this.skuName = skuName;
        this.salePriceCent = salePriceCent;
    }

    /**
     * 目录规格主键。
     */
    private Long skuId;
    /**
     * 下单时的商品名称。
     */
    private String spuName;
    /**
     * 下单时的规格名称。
     */
    private String skuName;
    /**
     * 成交单价，单位为分。
     */
    private Long salePriceCent;
}
