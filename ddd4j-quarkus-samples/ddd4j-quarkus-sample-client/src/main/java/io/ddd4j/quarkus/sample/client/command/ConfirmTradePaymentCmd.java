package io.ddd4j.quarkus.sample.client.command;

import io.ddd4j.core.cqrs.command.Command;
import lombok.ToString;
import lombok.Value;

/**
 * 按租户和订单号确认已收款金额，金额单位为分。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Value
public class ConfirmTradePaymentCmd implements Command {

    /**
     * 将支付凭据与指定租户的一笔订单绑定。
     *
     * @param tenantId 当前租户标识
     * @param orderNo 租户内唯一的订单号
     * @param paidAmountCent 实付金额，单位为分
     * @param idempotencyKey 首次支付请求的幂等键
     */
    public ConfirmTradePaymentCmd(String tenantId, String orderNo, Long paidAmountCent,
            String idempotencyKey) {
        this.tenantId = tenantId;
        this.orderNo = orderNo;
        this.paidAmountCent = paidAmountCent;
        this.idempotencyKey = idempotencyKey;
    }

    /**
     * 业务所属租户标识。
     */
    String tenantId;
    /**
     * 租户内唯一的业务订单号。
     */
    String orderNo;
    /**
     * 已确认的实付金额，单位为人民币分。
     */
    Long paidAmountCent;
    /**
     * 请求键仅用于本次支付校验，禁止记录到日志。
     */
    @ToString.Exclude
    String idempotencyKey;
}
