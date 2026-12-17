package io.ddd4j.quarkus.sample.shiro;

import io.ddd4j.core.auth.AuthRequest;
import io.ddd4j.core.util.SubjectKit;
import io.ddd4j.kit.lang.StrKit;
import io.ddd4j.quarkus.sample.auth.common.TradeLogin;
import io.ddd4j.quarkus.sample.auth.common.SessionMembers;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.interceptor.InvocationContext;
import jakarta.ws.rs.ForbiddenException;
import org.apache.shiro.mgt.DefaultSecurityManager;
import org.apache.shiro.realm.SimpleAccountRealm;
import org.apache.shiro.subject.Subject;

import java.util.List;

/** 容器拥有单个安全管理器，Realm 和请求主体共用同一份成员授权。 */
@Singleton
public class ShiroSessions implements TradeLogin {

    private final DefaultSecurityManager manager;

    /**
     * 按演示成员创建本地 Realm。
     *
     * @param members 账号与授权来源
     */
    @Inject
    public ShiroSessions(SessionMembers members) {
        manager = new DefaultSecurityManager(new MemberRealm(members));
    }

    /**
     * 在请求线程执行调用。Shiro 在正常和异常返回时均恢复原主体。
     * @param invocation 当前资源调用
     * @param sessionId 请求头携带的会话编号
     * @return 资源方法的返回值
     */
    public Object invoke(InvocationContext invocation, String sessionId) {
        Subject.Builder builder = new Subject.Builder(manager);
        if (StrKit.isNotBlank(sessionId)) {
            builder.sessionId(sessionId);
        }
        return builder.buildSubject().execute(invocation::proceed);
    }

    @Override
    public String login(AuthRequest request, String credential) {
        if (StrKit.isBlank(credential)) {
            throw new ForbiddenException();
        }
        return SubjectKit.login(request.extra("credential", credential));
    }

    @PreDestroy
    void close() {
        manager.destroy();
    }

    private static final class MemberRealm extends SimpleAccountRealm {

        private MemberRealm(SessionMembers members) {
            for (String name : List.of("alice", "bob")) {
                members.credential(name).ifPresent(key -> {
                    addAccount(name, key, members.role(name));
                    members.permissions(name).forEach(getUser(name)::addStringPermission);
                });
            }
        }
    }
}
