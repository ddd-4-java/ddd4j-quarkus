package io.ddd4j.quarkus.sample.auth.common;

import io.ddd4j.kit.lang.StrKit;
import io.ddd4j.quarkus.sample.app.rbac.RbacService;
import io.ddd4j.quarkus.sample.bootstrap.rbac.RbacConfig;
import io.ddd4j.quarkus.sample.domain.rbac.model.User;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** 只读的演示成员表。租户与授权均来自服务端，缺少口令时该账号关闭。 */
@ApplicationScoped
public class TradeMembers implements SessionMembers {

    /** 由 CDI 创建并注入当前宿主的依赖。 */
    public TradeMembers() {
    }

    @PostConstruct
    void registerMembers() {
        accounts.createPermission(READ, "查询商品和订单");
        accounts.createPermission(WRITE, "商品和订单写入");
        accounts.createPermission(CANCEL, "撤销订单");
        accounts.createRole("merchant", "商户", Set.of(READ, WRITE, CANCEL));
        accounts.createRole("reader", "只读成员", Set.of(READ));
        // 配置注入完成后才注册可登录的成员，配置缺失或口令相同时默认关闭。
        credential("alice").ifPresent(key ->
                accounts.createUser("alice", key, "商户", Set.of("merchant"), Set.of()));
        credential("bob").ifPresent(key ->
                accounts.createUser("bob", key, "访客", Set.of("reader"), Set.of()));
    }

    private final RbacService accounts = RbacConfig.newService();

    /** 演示成员所属的租户。 */
    public static final String TENANT = "east";
    /** 查询商品和订单。 */
    public static final String READ = "trade:read";
    /** 维护商品和执行订单操作。 */
    public static final String WRITE = "trade:write";
    /** 撤销未履约订单。 */
    public static final String CANCEL = "trade:cancel";

    @ConfigProperty(name = "trade.alice-key")
    Optional<String> writer;

    @ConfigProperty(name = "trade.bob-key")
    Optional<String> reader;

    /**
     * 取得演示成员的交易权限。
     *
     * @param name 登录名
     * @return 权限列表，未知成员为空
     */
    @Override
    public List<String> permissions(String name) {
        User user = accounts.getUser(name);
        return Objects.isNull(user) ? List.of() : List.copyOf(accounts.computeEffectivePermissions(user));
    }

    /**
     * 取得已验证成员的角色。
     *
     * @param name 登录名
     * @return 角色编码
     */
    @Override
    public String role(String name) {
        Set<String> roles = accounts.listRoleCodesOfUser(name);
        if (roles.size() != 1) {
            throw new IllegalStateException("交易成员需要且仅能关联一个演示角色");
        }
        return roles.iterator().next();
    }

    /**
     * 读取独立配置的账号口令。
     *
     * @param name 登录名
     * @return 未配置、重用或账号未知时为空
     */
    @Override
    public Optional<String> credential(String name) {
        if (writer.isPresent() && writer.equals(reader)) {
            return Optional.empty();
        }
        if ("alice".equals(name)) {
            return writer.filter(StrKit::isNotBlank);
        }
        if ("bob".equals(name)) {
            return reader.filter(StrKit::isNotBlank);
        }
        return Optional.empty();
    }

    boolean matches(String name, String supplied) {
        return StrKit.isNotBlank(supplied) && credential(name).filter(key -> MessageDigest.isEqual(
                key.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))).isPresent();
    }
}
