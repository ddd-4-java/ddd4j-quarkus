package io.ddd4j.quarkus.sample.client.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 商品与可售规格的对外视图，不暴露领域事件和仓储。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class GoodsSpuVO {

    /** 创建返回对象，由应用根据本次查询结果填充。 */
    public GoodsSpuVO() {
    }

    private Long id;
    private String tenantId;
    private String spuCode;
    private String spuName;
    private String productKind;
    private Long categoryId;
    private List<String> imageUrls;
    private List<String> applicableShopIds;
    private String reviewState;
    private String reviewNote;
    private Integer isVisible;
    private Integer isOnSale;
    private Long createdBy;
    private LocalDateTime createdTime;
    private Long updatedBy;
    private LocalDateTime updatedTime;
    private Integer deleted;
    private List<GoodsSkuVO> skus;
}
