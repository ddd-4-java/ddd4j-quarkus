package io.ddd4j.quarkus.sample.auth.common;

import io.ddd4j.core.auth.AuthRequest;

/** 只有 Shiro Realm 需要凭证，禁止把它写进 Sa-Token 的扩展声明。 */
@FunctionalInterface
public interface TradeLogin {
    /**
     * 交由后端创建会话。
     *
     * @param request 已验证的主体和超时配置
     * @param credential 仅供需要二次校验的后端使用
     * @return 后端令牌
     */
    String login(AuthRequest request, String credential);
}
