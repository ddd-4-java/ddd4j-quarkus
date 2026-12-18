package io.ddd4j.quarkus.sample.auth.common;

import java.util.List;
import java.util.Optional;

/** 认证后端读取的服务端授权数据。轻量演示与交易应用分别提供实现。 */
public interface SessionMembers {

    /**
     * 读取用户角色。
     * @param name 账号标识
     * @return 当前成员的角色
     */
    String role(String name);

    /**
     * 计算用户权限。
     * @param name 账号标识
     * @return 当前成员的有效权限，未知成员无权限
     */
    List<String> permissions(String name);

    /**
     * 查询本地 Realm 所需的登录信息。
     * @param name 账号标识
     * @return Shiro 本地 Realm 的账号凭据，缺失时不创建账号
     */
    Optional<String> credential(String name);
}
