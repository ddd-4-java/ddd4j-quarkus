package io.ddd4j.quarkus.sample.app.rbac;

import lombok.Value;

/**
 * 由服务端维护的登录名、业务操作人和授权租户的对应关系。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Value
public class TradeMember {

    /**
     * 绑定登录名、操作人和获准访问的租户。
     *
     * @param loginId 登录名
     * @param operatorId 当前操作人编号
     * @param tenantId 当前租户标识
     */
    public TradeMember(String loginId, long operatorId, String tenantId) {
        this.loginId = loginId;
        this.operatorId = operatorId;
        this.tenantId = tenantId;
    }

    /**
     * 经原生认证确认的登录名。
     */
    String loginId;
    /**
     * 记录在业务表中的操作人编号。
     */
    long operatorId;
    /**
     * 当前账号获准访问的租户标识。
     */
    String tenantId;
}
