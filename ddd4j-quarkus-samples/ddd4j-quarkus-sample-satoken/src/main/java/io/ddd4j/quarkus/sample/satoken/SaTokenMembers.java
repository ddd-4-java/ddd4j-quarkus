package io.ddd4j.quarkus.sample.satoken;

import io.ddd4j.core.auth.AuthPrincipal;
import io.ddd4j.core.auth.AuthRequest;
import io.ddd4j.core.subject.SubjectDataProvider;
import io.ddd4j.core.util.SubjectKit;
import io.ddd4j.quarkus.sample.auth.common.TradeLogin;
import io.ddd4j.quarkus.sample.auth.common.SessionMembers;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.util.List;

/** 扩展负责读取 satoken 请求头。业务只提供角色、权限和已验证的身份。 */
@Singleton
public class SaTokenMembers implements SubjectDataProvider, TradeLogin {

    /** 由 CDI 创建并注入当前宿主的依赖。 */
    public SaTokenMembers() {
    }

    @Inject
    SessionMembers members;

    @Override
    public String login(AuthRequest request, String credential) {
        return SubjectKit.login(request);
    }

    @Override
    public List<String> getRoleList(AuthPrincipal principal) {
        String name = String.valueOf(principal.getLoginId());
        return members.permissions(name).isEmpty() ? List.of() : List.of(members.role(name));
    }

    @Override
    public List<String> getPermissionList(AuthPrincipal principal) {
        return members.permissions(String.valueOf(principal.getLoginId()));
    }
}
