package io.ddd4j.quarkus.sample.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.ddd4j.core.context.ThreadContext;
import io.ddd4j.quarkus.sample.domain.goods.model.GoodsSku;
import io.ddd4j.quarkus.sample.domain.goods.model.GoodsSpu;
import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrder;
import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrderItem;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/**
 * 四张业务表的列契约。各框架只声明列映射，统一在这里组装不可变的成交快照。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
public final class TradeRows {
    /**
     * 宿主校验身份后绑定的数字操作人。
     */
    public static final String OPERATOR_ID = "sample.operatorId";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private TradeRows() {
    }

    /**
     * 同步交易从当前请求作用域读取可信操作人，匿名样例使用系统身份。
     *
     * @return 当前操作人编号
     */
    public static long operatorId() {
        Object operator = ThreadContext.get(OPERATOR_ID);
        return Objects.isNull(operator) ? 0L : (Long) operator;
    }

    /**
     * 将商品字符串列表写成数据库 JSON 数组。
     *
     * @param shopIds 要保存的字符串列表，可以为空引用
     * @return JSON 数组，空引用保留为空
     * @throws IllegalStateException 无法将列表序列化为 JSON
     */
    private static String writeStringList(List<String> shopIds) {
        if (Objects.isNull(shopIds)) {
            return null;
        }
        try {
            return JSON.writeValueAsString(shopIds);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("无法写入字符串数组", failure);
        }
    }

    /**
     * 读取商品 JSON 数组并返回不可变列表。
     *
     * @param shopIds 数据库中的 JSON 数组，可以为空引用
     * @return 解析后的列表，空引用保留为空
     * @throws IllegalStateException 无法将 JSON 解析为字符串列表
     */
    private static List<String> readStringList(String shopIds) {
        if (Objects.isNull(shopIds)) {
            return null;
        }
        try {
            return List.copyOf(JSON.readValue(shopIds, STRING_LIST));
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("无法读取字符串数组", failure);
        }
    }

    /**
     * 业务行共用的主键、租户与审计列。
     *
     * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
     * @since 3.3.x
     */
    public interface Row {
        /**
         * 读取当前行的数据库主键。
         *
         * @return 当前行的数据库主键
         */
        Long getId();

        /**
         * 读取业务租户编号。
         *
         * @return 业务租户编号
         */
        String getTenantId();

        /**
         * 设置业务租户编号。
         *
         * @param tenantId 业务租户编号
         */
        void setTenantId(String tenantId);

        /**
         * 读取创建者编号。
         *
         * @return 创建者编号
         */
        long getCreatedBy();

        /**
         * 读取创建时间。
         *
         * @return 创建时间
         */
        LocalDateTime getCreatedTime();

        /**
         * 读取最近更新者编号。
         *
         * @return 最近更新者编号
         */
        long getUpdatedBy();

        /**
         * 读取最近更新时间。
         *
         * @return 最近更新时间
         */
        LocalDateTime getUpdatedTime();

        /**
         * 读取逻辑删除标记。
         *
         * @return 逻辑删除标记
         */
        byte getDeleted();
    }

    /**
     * goods_spu 的列映射与聚合恢复。
     *
     * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
     * @since 3.3.x
     */
    public interface GoodsSpuRow extends Row {
        /**
         * 读取租户内稳定商品编码，创建后不可变。
         *
         * @return 租户内稳定商品编码，创建后不可变
         */
        String getSpuCode();

        /**
         * 设置租户内稳定商品编码，创建后不可变。
         *
         * @param spuCode 租户内稳定商品编码，创建后不可变
         */
        void setSpuCode(String spuCode);

        /**
         * 读取对客商品名称。
         *
         * @return 对客商品名称
         */
        String getSpuName();

        /**
         * 设置对客商品名称。
         *
         * @param spuName 对客商品名称
         */
        void setSpuName(String spuName);

        /**
         * 读取商品形态：PACKAGE套餐，VOUCHER代金券，OTHER其他已识别形态。
         *
         * @return 商品形态：PACKAGE 套餐，VOUCHER 代金券，OTHER 其他已识别形态
         */
        String getProductKind();

        /**
         * 设置商品形态：PACKAGE套餐，VOUCHER代金券，OTHER其他已识别形态。
         *
         * @param productKind 商品形态：PACKAGE 套餐，VOUCHER 代金券，OTHER 其他已识别形态
         */
        void setProductKind(String productKind);

        /**
         * 读取业务商品分类主键，未归类时为空。
         *
         * @return 业务商品分类主键，未归类时为空
         */
        Long getCategoryId();

        /**
         * 设置业务商品分类主键，未归类时为空。
         *
         * @param categoryId 业务商品分类主键，未归类时为空
         */
        void setCategoryId(Long categoryId);

        /**
         * 读取有序商品图片地址数组，首项为主图。
         *
         * @return 有序商品图片地址数组，首项为主图
         */
        String getImageUrls();

        /**
         * 设置有序商品图片地址数组，首项为主图。
         *
         * @param imageUrls 有序商品图片地址数组，首项为主图
         */
        void setImageUrls(String imageUrls);

        /**
         * 读取适用的本地门店ID字符串数组；空数组表示无适用门店，NULL表示范围待确认，不表示全部门店。
         *
         * @return 适用的本地门店ID字符串数组；空数组表示无适用门店，NULL表示范围待确认，不表示全部门店
         */
        String getApplicableShopIds();

        /**
         * 设置适用的本地门店ID字符串数组；空数组表示无适用门店，NULL表示范围待确认，不表示全部门店。
         *
         * @param applicableShopIds 适用的本地门店ID字符串数组；空数组表示无适用门店，NULL表示范围待确认，不表示全部门店
         */
        void setApplicableShopIds(String applicableShopIds);

        /**
         * 读取本次商品资料审核进度：DRAFT草稿，PENDING待审，APPROVED通过，REJECTED驳回。
         *
         * @return 本次商品资料审核进度：DRAFT 草稿，PENDING 待审，APPROVED 通过，REJECTED 驳回
         */
        String getReviewState();

        /**
         * 设置本次商品资料审核进度：DRAFT草稿，PENDING待审，APPROVED通过，REJECTED驳回。
         *
         * @param reviewState 本次商品资料审核进度：DRAFT 草稿，PENDING 待审，APPROVED 通过，REJECTED 驳回
         */
        void setReviewState(String reviewState);

        /**
         * 读取最近一次业务审核意见。
         *
         * @return 最近一次业务审核意见
         */
        String getReviewNote();

        /**
         * 设置最近一次业务审核意见。
         *
         * @param reviewNote 最近一次业务审核意见
         */
        void setReviewNote(String reviewNote);

        /**
         * 读取是否展示给顾客：0隐藏，1展示；独立于可售状态。
         *
         * @return 是否展示给顾客：0 隐藏，1 展示；独立于可售状态
         */
        Integer getIsVisible();

        /**
         * 设置是否展示给顾客：0隐藏，1展示；独立于可售状态。
         *
         * @param isVisible 是否展示给顾客：0 隐藏，1 展示；独立于可售状态
         */
        void setIsVisible(Integer isVisible);

        /**
         * 读取业务是否开放购买：0停售，1可售；仍需校验门店、规格及库存规则。
         *
         * @return 业务是否开放购买：0 停售，1 可售；仍需校验门店、规格及库存规则
         */
        Integer getIsOnSale();

        /**
         * 设置业务是否开放购买：0停售，1可售；仍需校验门店、规格及库存规则。
         *
         * @param isOnSale 业务是否开放购买：0 停售，1 可售；仍需校验门店、规格及库存规则
         */
        void setIsOnSale(Integer isOnSale);

        /**
         * 从已通过领域校验的对象取得写入值，审计由持久化框架维护。
         *
         * @param model 待写入的领域对象
         */
        default void copyFrom(GoodsSpu model) {
            setTenantId(model.getTenantId());
            setSpuCode(model.getSpuCode());
            setSpuName(model.getSpuName());
            setProductKind(model.getProductKind());
            setCategoryId(model.getCategoryId());
            setImageUrls(writeStringList(model.getImageUrls()));
            setApplicableShopIds(writeStringList(model.getApplicableShopIds()));
            setReviewState(model.getReviewState());
            setReviewNote(model.getReviewNote());
            setIsVisible(model.getIsVisible());
            setIsOnSale(model.getIsOnSale());
        }

        /**
         * 将行恢复为领域对象，避免触发创建事件。
         *
         * @param skus 按主键排序的有效规格
         * @return 恢复后的GoodsSpu，不附加新事件
         */
        default GoodsSpu restore(List<GoodsSku> skus) {
            return GoodsSpu.restore(
                    getId(), getTenantId(), getSpuCode(),
                    getSpuName(), getProductKind(), getCategoryId(),
                    readStringList(getImageUrls()), readStringList(getApplicableShopIds()), getReviewState(),
                    getReviewNote(), getIsVisible(), getIsOnSale(),
                    getCreatedBy(), getCreatedTime(), getUpdatedBy(),
                    getUpdatedTime(), (int) getDeleted(), skus);
        }

        /**
         * 为响应式仓储的批量装配读取商品主行，待同一连接取回有效规格后再调用 {@link #restore(List)}。
         *
         * @return 尚未装配有效规格的只读商品数据，不能用于修改或直接返回给业务方
         */
        default GoodsSpu restoreHeader() {
            return GoodsSpu.restoreHeader(
                    getId(), getTenantId(), getSpuCode(),
                    getSpuName(), getProductKind(), getCategoryId(),
                    readStringList(getImageUrls()), readStringList(getApplicableShopIds()), getReviewState(),
                    getReviewNote(), getIsVisible(), getIsOnSale(),
                    getCreatedBy(), getCreatedTime(), getUpdatedBy(),
                    getUpdatedTime(), (int) getDeleted());
        }
    }

    /**
     * goods_sku 的列映射与聚合恢复。
     *
     * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
     * @since 3.3.x
     */
    public interface GoodsSkuRow extends Row {
        /**
         * 读取所属本地商品主键。
         *
         * @return 所属本地商品主键
         */
        Long getSpuId();

        /**
         * 设置所属本地商品主键。
         *
         * @param spuId 所属本地商品主键
         */
        void setSpuId(Long spuId);

        /**
         * 读取租户内稳定规格编码，创建后不可变。
         *
         * @return 租户内稳定规格编码，创建后不可变
         */
        String getSkuCode();

        /**
         * 设置租户内稳定规格编码，创建后不可变。
         *
         * @param skuCode 租户内稳定规格编码，创建后不可变
         */
        void setSkuCode(String skuCode);

        /**
         * 读取可购买的规格名称。
         *
         * @return 可购买的规格名称
         */
        String getSkuName();

        /**
         * 设置可购买的规格名称。
         *
         * @param skuName 可购买的规格名称
         */
        void setSkuName(String skuName);

        /**
         * 读取当前销售单价，人民币分；NULL表示尚未定价，0表示免费。
         *
         * @return 当前销售单价，人民币分；NULL表示尚未定价，0表示免费
         */
        Long getSalePriceCent();

        /**
         * 设置当前销售单价，人民币分；NULL表示尚未定价，0表示免费。
         *
         * @param salePriceCent 当前销售单价，人民币分；NULL表示尚未定价，0表示免费
         */
        void setSalePriceCent(Long salePriceCent);

        /**
         * 读取展示参考价，人民币分；未设置时为空。
         *
         * @return 展示参考价，人民币分；未设置时为空
         */
        Long getListPriceCent();

        /**
         * 设置展示参考价，人民币分；未设置时为空。
         *
         * @param listPriceCent 展示参考价，人民币分；未设置时为空
         */
        void setListPriceCent(Long listPriceCent);

        /**
         * 读取库存规则：UNSET待配置，UNLIMITED不限量，LIMITED限量。
         *
         * @return 库存规则：UNSET 待配置，UNLIMITED 不限量，LIMITED 限量
         */
        String getStockMode();

        /**
         * 设置库存规则：UNSET待配置，UNLIMITED不限量，LIMITED限量。
         *
         * @param stockMode 库存规则：UNSET 待配置，UNLIMITED 不限量，LIMITED 限量
         */
        void setStockMode(String stockMode);

        /**
         * 读取该规格配置的销售总量上限；仅限量时有值，不表示实时可用库存。
         *
         * @return 该规格配置的销售总量上限；仅限量时有值，不表示实时可用库存
         */
        Long getStockLimit();

        /**
         * 设置该规格配置的销售总量上限；仅限量时有值，不表示实时可用库存。
         *
         * @param stockLimit 该规格配置的销售总量上限；仅限量时有值，不表示实时可用库存
         */
        void setStockLimit(Long stockLimit);

        /**
         * 从已通过领域校验的对象取得写入值，审计由持久化框架维护。
         *
         * @param model 待写入的领域对象
         * @param spuId 父商品主键
         */
        default void copyFrom(GoodsSku model, Long spuId) {
            setTenantId(model.getTenantId());
            setSpuId(spuId);
            setSkuCode(model.getSkuCode());
            setSkuName(model.getSkuName());
            setSalePriceCent(model.getSalePriceCent());
            setListPriceCent(model.getListPriceCent());
            setStockMode(model.getStockMode());
            setStockLimit(model.getStockLimit());
        }

        /**
         * 将行恢复为领域对象，避免触发创建事件。
         *
         * @return 恢复后的GoodsSku，不附加新事件
         */
        default GoodsSku restore() {
            return GoodsSku.builder()
                    .id(getId())
                    .tenantId(getTenantId())
                    .spuId(getSpuId())
                    .skuCode(getSkuCode())
                    .skuName(getSkuName())
                    .salePriceCent(getSalePriceCent())
                    .listPriceCent(getListPriceCent())
                    .stockMode(getStockMode())
                    .stockLimit(getStockLimit())
                    .createdBy(getCreatedBy())
                    .createdTime(getCreatedTime())
                    .updatedBy(getUpdatedBy())
                    .updatedTime(getUpdatedTime())
                    .deleted((int) getDeleted())
                    .build();
        }
    }

    /**
     * trade_order 的列映射与聚合恢复。
     *
     * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
     * @since 3.3.x
     */
    public interface TradeOrderRow extends Row {
        /**
         * 读取租户内稳定业务订单号，推送及补查共用。
         *
         * @return 租户内稳定业务订单号，推送及补查共用
         */
        String getOrderNo();

        /**
         * 设置租户内稳定业务订单号，推送及补查共用。
         *
         * @param orderNo 租户内稳定业务订单号，推送及补查共用
         */
        void setOrderNo(String orderNo);

        /**
         * 读取业务交易形态，如团购GROUP_BUY或预付PREPAY；未确认时为空。
         *
         * @return 业务交易形态，如团购 GROUP_BUY 或预付 PREPAY；未确认时为空
         */
        String getOrderKind();

        /**
         * 设置业务交易形态，如团购GROUP_BUY或预付PREPAY；未确认时为空。
         *
         * @param orderKind 业务交易形态，如团购 GROUP_BUY 或预付 PREPAY；未确认时为空
         */
        void setOrderKind(String orderKind);

        /**
         * 读取约定履约方式，如凭券使用VOUCHER、到店自提PICKUP或预约RESERVATION；未确认时为空。
         *
         * @return 约定履约方式，如凭券使用 VOUCHER、到店自提 PICKUP 或预约 RESERVATION；未确认时为空
         */
        String getFulfillmentMode();

        /**
         * 设置约定履约方式，如凭券使用VOUCHER、到店自提PICKUP或预约RESERVATION；未确认时为空。
         *
         * @param fulfillmentMode 约定履约方式，如凭券使用 VOUCHER、到店自提 PICKUP 或预约 RESERVATION；未确认时为空
         */
        void setFulfillmentMode(String fulfillmentMode);

        /**
         * 读取已确认的本地下单门店ID。
         *
         * @return 已确认的本地下单门店ID
         */
        Long getShopId();

        /**
         * 设置已确认的本地下单门店ID。
         *
         * @param shopId 已确认的本地下单门店ID
         */
        void setShopId(Long shopId);

        /**
         * 读取已确认的本地买家ID。
         *
         * @return 已确认的本地买家ID
         */
        Long getBuyerId();

        /**
         * 设置已确认的本地买家ID。
         *
         * @param buyerId 已确认的本地买家ID
         */
        void setBuyerId(Long buyerId);

        /**
         * 读取交易生命周期：CREATED已创建，AWAITING_PAYMENT待支付，CONFIRMED已成立，CANCELLED已取消，CLOSED已关闭；未知为空。
         *
         * @return 交易生命周期：CREATED 已创建，AWAITING_PAYMENT 待支付，CONFIRMED 已成立，CANCELLED 已取消，CLOSED 已关闭；未知为空
         */
        String getOrderState();

        /**
         * 设置交易生命周期：CREATED已创建，AWAITING_PAYMENT待支付，CONFIRMED已成立，CANCELLED已取消，CLOSED已关闭；未知为空。
         *
         * @param orderState 交易生命周期：CREATED 已创建，AWAITING_PAYMENT 待支付，CONFIRMED 已成立，CANCELLED 已取消，CLOSED 已关闭；未知为空
         */
        void setOrderState(String orderState);

        /**
         * 读取履约结果：PENDING待履约，PARTIAL部分完成，FULFILLED全部完成，EXPIRED已过期；未知为空。
         *
         * @return 履约结果：PENDING 待履约，PARTIAL 部分完成，FULFILLED 全部完成，EXPIRED 已过期；未知为空
         */
        String getFulfillmentState();

        /**
         * 设置履约结果：PENDING待履约，PARTIAL部分完成，FULFILLED全部完成，EXPIRED已过期；未知为空。
         *
         * @param fulfillmentState 履约结果：PENDING 待履约，PARTIAL 部分完成，FULFILLED 全部完成，EXPIRED 已过期；未知为空
         */
        void setFulfillmentState(String fulfillmentState);

        /**
         * 读取最近已确认的退款处理状态：NONE无退款，PROCESSING处理中，SUCCEEDED成功，FAILED失败；未知为空。
         *
         * @return 最近已确认的退款处理状态：NONE 无退款，PROCESSING 处理中，SUCCEEDED 成功，FAILED 失败；未知为空
         */
        String getRefundState();

        /**
         * 设置最近已确认的退款处理状态：NONE无退款，PROCESSING处理中，SUCCEEDED成功，FAILED失败；未知为空。
         *
         * @param refundState 最近已确认的退款处理状态：NONE 无退款，PROCESSING 处理中，SUCCEEDED 成功，FAILED 失败；未知为空
         */
        void setRefundState(String refundState);

        /**
         * 读取业务下单时间，UTC；未知为空。
         *
         * @return 业务下单时间，UTC；未知为空
         */
        LocalDateTime getPlacedTime();

        /**
         * 设置业务下单时间，UTC；未知为空。
         *
         * @param placedTime 业务下单时间，UTC；未知为空
         */
        void setPlacedTime(LocalDateTime placedTime);

        /**
         * 读取支付成功时间，UTC；未知为空。
         *
         * @return 支付成功时间，UTC；未知为空
         */
        LocalDateTime getPaidTime();

        /**
         * 设置支付成功时间，UTC；未知为空。
         *
         * @param paidTime 支付成功时间，UTC；未知为空
         */
        void setPaidTime(LocalDateTime paidTime);

        /**
         * 读取整单优惠前金额，人民币分；未知为空。
         *
         * @return 整单优惠前金额，人民币分；未知为空
         */
        Long getGrossAmountCent();

        /**
         * 设置整单优惠前金额，人民币分；未知为空。
         *
         * @param grossAmountCent 整单优惠前金额，人民币分；未知为空
         */
        void setGrossAmountCent(Long grossAmountCent);

        /**
         * 读取商家承担的优惠金额，人民币分；未知为空。
         *
         * @return 商家承担的优惠金额，人民币分；未知为空
         */
        Long getMerchantDiscountCent();

        /**
         * 设置商家承担的优惠金额，人民币分；未知为空。
         *
         * @param merchantDiscountCent 商家承担的优惠金额，人民币分；未知为空
         */
        void setMerchantDiscountCent(Long merchantDiscountCent);

        /**
         * 读取买家实际支付金额，人民币分；未知为空，不扣减后续退款。
         *
         * @return 买家实际支付金额，人民币分；未知为空，不扣减后续退款
         */
        Long getPaidAmountCent();

        /**
         * 设置买家实际支付金额，人民币分；未知为空，不扣减后续退款。
         *
         * @param paidAmountCent 买家实际支付金额，人民币分；未知为空，不扣减后续退款
         */
        void setPaidAmountCent(Long paidAmountCent);

        /**
         * 读取首次确认请求的SHA-256摘要。
         *
         * @return 首次确认请求的 SHA-256 摘要
         */
        String getPaymentKeyHash();

        /**
         * 设置首次确认请求的SHA-256摘要。
         *
         * @param paymentKeyHash 首次确认请求的 SHA-256 摘要
         */
        void setPaymentKeyHash(String paymentKeyHash);

        /**
         * 读取首次确认操作人。
         *
         * @return 首次确认操作人
         */
        Long getPaymentConfirmedBy();

        /**
         * 设置首次确认操作人。
         *
         * @param paymentConfirmedBy 首次确认操作人
         */
        void setPaymentConfirmedBy(Long paymentConfirmedBy);

        /**
         * 读取首次确认时的更新审计时间。
         *
         * @return 首次确认时的更新审计时间
         */
        LocalDateTime getPaymentConfirmedTime();

        /**
         * 设置首次确认时的更新审计时间。
         *
         * @param paymentConfirmedTime 首次确认时的更新审计时间
         */
        void setPaymentConfirmedTime(LocalDateTime paymentConfirmedTime);

        /**
         * 从已通过领域校验的对象取得写入值，审计由持久化框架维护。
         *
         * @param model 待写入的领域对象
         */
        default void copyFrom(TradeOrder model) {
            if (Objects.isNull(model.id()) && !"AWAITING_PAYMENT".equals(model.getOrderState())) {
                throw new IllegalArgumentException("新订单须先保存待支付状态，再锁定订单办理支付或取消");
            }
            setTenantId(model.getTenantId());
            setOrderNo(model.getOrderNo());
            setOrderKind(model.getOrderKind());
            setFulfillmentMode(model.getFulfillmentMode());
            setShopId(model.getShopId());
            setBuyerId(model.getBuyerId());
            setOrderState(model.getOrderState());
            setFulfillmentState(model.getFulfillmentState());
            setRefundState(model.getRefundState());
            setPlacedTime(Objects.isNull(model.id()) ? LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS) : model.getPlacedTime());
            setPaidTime(model.getPaidTime());
            setGrossAmountCent(model.getGrossAmountCent());
            setMerchantDiscountCent(model.getMerchantDiscountCent());
            setPaidAmountCent(model.getPaidAmountCent());
            setPaymentKeyHash(model.paymentKeyHash());
            setPaymentConfirmedBy(model.paymentConfirmedBy());
            setPaymentConfirmedTime(model.paymentConfirmedTime());
        }

        /**
         * 将行恢复为领域对象，避免触发创建事件。
         *
         * @param items 按行号排序的成交明细
         * @return 恢复后的TradeOrder，不附加新事件
         */
        default TradeOrder restore(List<TradeOrderItem> items) {
            return TradeOrder.restore(
                    getId(), getTenantId(), getOrderNo(),
                    getOrderKind(), getFulfillmentMode(), getShopId(),
                    getBuyerId(), getOrderState(), getFulfillmentState(),
                    getRefundState(), getPlacedTime(), getPaidTime(),
                    getGrossAmountCent(), getMerchantDiscountCent(), getPaidAmountCent(),
                    getPaymentKeyHash(), getPaymentConfirmedBy(), getPaymentConfirmedTime(),
                    getCreatedBy(), getCreatedTime(), getUpdatedBy(),
                    getUpdatedTime(), (int) getDeleted(), items);
        }

        /**
         * 为响应式仓储的批量装配读取订单主行，待同一连接取回成交明细后再调用 {@link #restore(List)}。
         *
         * @return 尚未装配成交明细的只读订单数据，不能用于修改或直接返回给业务方
         */
        default TradeOrder restoreHeader() {
            return TradeOrder.restoreHeader(
                    getId(), getTenantId(), getOrderNo(),
                    getOrderKind(), getFulfillmentMode(), getShopId(),
                    getBuyerId(), getOrderState(), getFulfillmentState(),
                    getRefundState(), getPlacedTime(), getPaidTime(),
                    getGrossAmountCent(), getMerchantDiscountCent(), getPaidAmountCent(),
                    getPaymentKeyHash(), getPaymentConfirmedBy(), getPaymentConfirmedTime(),
                    getCreatedBy(), getCreatedTime(), getUpdatedBy(),
                    getUpdatedTime(), (int) getDeleted());
        }
    }

    /**
     * trade_order_item 的列映射与聚合恢复。
     *
     * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
     * @since 3.3.x
     */
    public interface TradeOrderItemRow extends Row {
        /**
         * 读取所属本地交易订单主键。
         *
         * @return 所属本地交易订单主键
         */
        Long getOrderId();

        /**
         * 设置所属本地交易订单主键。
         *
         * @param orderId 所属本地交易订单主键
         */
        void setOrderId(Long orderId);

        /**
         * 读取订单内稳定行号，从1开始；重复同步复用原行号。
         *
         * @return 订单内稳定行号，从1开始；重复同步复用原行号
         */
        Integer getLineNo();

        /**
         * 设置订单内稳定行号，从1开始；重复同步复用原行号。
         *
         * @param lineNo 订单内稳定行号，从1开始；重复同步复用原行号
         */
        void setLineNo(Integer lineNo);

        /**
         * 读取经确认的本地规格主键；目录未匹配时允许为空。
         *
         * @return 经确认的本地规格主键；目录未匹配时允许为空
         */
        Long getSkuId();

        /**
         * 设置经确认的本地规格主键；目录未匹配时允许为空。
         *
         * @param skuId 经确认的本地规格主键；目录未匹配时允许为空
         */
        void setSkuId(Long skuId);

        /**
         * 读取购买时的商品名称，未知为空。
         *
         * @return 购买时的商品名称，未知为空
         */
        String getProductNameSnapshot();

        /**
         * 设置购买时的商品名称，未知为空。
         *
         * @param productNameSnapshot 购买时的商品名称，未知为空
         */
        void setProductNameSnapshot(String productNameSnapshot);

        /**
         * 读取购买时的规格名称，未知为空。
         *
         * @return 购买时的规格名称，未知为空
         */
        String getSkuNameSnapshot();

        /**
         * 设置购买时的规格名称，未知为空。
         *
         * @param skuNameSnapshot 购买时的规格名称，未知为空
         */
        void setSkuNameSnapshot(String skuNameSnapshot);

        /**
         * 读取该行购买数量，未知为空。
         *
         * @return 该行购买数量，未知为空
         */
        Long getQuantity();

        /**
         * 设置该行购买数量，未知为空。
         *
         * @param quantity 该行购买数量，未知为空
         */
        void setQuantity(Long quantity);

        /**
         * 读取订单确认的商品单价，人民币分；未知为空。
         *
         * @return 订单确认的商品单价，人民币分；未知为空
         */
        Long getUnitPriceCent();

        /**
         * 设置订单确认的商品单价，人民币分；未知为空。
         *
         * @param unitPriceCent 订单确认的商品单价，人民币分；未知为空
         */
        void setUnitPriceCent(Long unitPriceCent);

        /**
         * 从已通过领域校验的对象取得写入值，审计由持久化框架维护。
         *
         * @param model   待写入的领域对象
         * @param orderId 父订单主键
         */
        default void copyFrom(TradeOrderItem model, Long orderId) {
            setTenantId(model.getTenantId());
            setOrderId(orderId);
            setLineNo(model.getLineNo());
            setSkuId(model.getSkuId());
            setProductNameSnapshot(model.getProductNameSnapshot());
            setSkuNameSnapshot(model.getSkuNameSnapshot());
            setQuantity(model.getQuantity());
            setUnitPriceCent(model.getUnitPriceCent());
        }

        /**
         * 将行恢复为领域对象，避免触发创建事件。
         *
         * @return 恢复后的TradeOrderItem，不附加新事件
         */
        default TradeOrderItem restore() {
            return TradeOrderItem.builder()
                    .id(getId())
                    .tenantId(getTenantId())
                    .orderId(getOrderId())
                    .lineNo(getLineNo())
                    .skuId(getSkuId())
                    .productNameSnapshot(getProductNameSnapshot())
                    .skuNameSnapshot(getSkuNameSnapshot())
                    .quantity(getQuantity())
                    .unitPriceCent(getUnitPriceCent())
                    .createdBy(getCreatedBy())
                    .createdTime(getCreatedTime())
                    .updatedBy(getUpdatedBy())
                    .updatedTime(getUpdatedTime())
                    .deleted((int) getDeleted())
                    .build();
        }
    }
}
