package io.ddd4j.quarkus.sample.auth.shiro;

import io.ddd4j.core.auth.AuthRequest;
import io.ddd4j.core.util.SubjectKit;
import io.ddd4j.kit.lang.StrKit;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.WebApplicationException;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.interceptor.InvocationContext;
import org.apache.shiro.mgt.DefaultSecurityManager;
import org.apache.shiro.realm.SimpleAccountRealm;
import org.apache.shiro.subject.ExecutionException;
import org.apache.shiro.subject.Subject;

/**
 * 演示账号的真实 Shiro Realm 与内存 Session 管理器；仅供本地示例。
 * 生产系统应从账号服务验证凭证，并配置持久化 SessionDAO。
 */
@ApplicationScoped
public class SampleShiroRuntime {

    /** 构造 SampleShiroRuntime 实例。 */
    public SampleShiroRuntime() {
    }

    private final Map<String, String> demoAccounts = Map.of(
            "alice", UUID.randomUUID().toString(),
            "bob", UUID.randomUUID().toString());
    private DefaultSecurityManager securityManager;

    /**
     * 仅限本地演示账号。由服务端为本次进程生成凭据，不接收或返回该凭据。
     *
     * @param request 待绑定的会话信息
     * @return Shiro 会话标识
     */
    String login(AuthRequest request) {
        String credential = demoAccounts.get(String.valueOf(request.getLoginId()));
        if (Objects.isNull(credential)) {
            throw new ForbiddenException();
        }
        return SubjectKit.login(request.extra("credential", credential));
    }

    @PostConstruct
    void initialize() {
        securityManager = new DefaultSecurityManager(new SampleRealm(demoAccounts));
    }

    /**
     * 用请求携带的原生 Session ID 恢复主体，并在方法结束时恢复线程上下文。
     *
     * @param invocation 当前资源方法调用
     * @param sessionId  X-Session-Id 请求头中的 Shiro Session ID
     * @return 资源方法结果
     * @throws Exception 资源方法抛出的异常
     */
    public Object invoke(InvocationContext invocation, String sessionId) throws Exception {
        Subject.Builder builder = new Subject.Builder(securityManager);
        if (StrKit.isNotBlank(sessionId)) {
            builder.sessionId(sessionId);
        }
        Subject subject = builder.buildSubject();
        // Shiro execute 使用 SubjectThreadState，在异常路径也会恢复原线程状态。
        try {
            return subject.execute(invocation::proceed);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof WebApplicationException) {
                throw (WebApplicationException) exception.getCause();
            }
            throw exception;
        }
    }

    @PreDestroy
    void close() {
        securityManager.destroy();
    }

    /**
     * 固定演示账号；使用 Shiro 自身的凭证匹配、角色和权限查询。
     */
    private static final class SampleRealm extends SimpleAccountRealm {
        private SampleRealm(Map<String, String> accounts) {
            accounts.forEach((name, credential) -> {
                addAccount(name, credential, "user");
                getUser(name).addStringPermission("profile:read");
            });
        }
    }
}
