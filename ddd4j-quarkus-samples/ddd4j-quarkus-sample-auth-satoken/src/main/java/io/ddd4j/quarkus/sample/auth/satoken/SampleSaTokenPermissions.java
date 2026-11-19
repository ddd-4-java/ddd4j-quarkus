package io.ddd4j.quarkus.sample.auth.satoken;

import io.ddd4j.core.auth.AuthPrincipal;
import io.ddd4j.core.subject.SubjectDataProvider;
import jakarta.inject.Singleton;

import java.util.List;

/**
 * 为会话示例提供演示角色和权限。
 */
@Singleton
class SampleSaTokenPermissions implements SubjectDataProvider {

    @Override
    public List<String> getRoleList(AuthPrincipal principal) {
        return List.of("user");
    }

    @Override
    public List<String> getPermissionList(AuthPrincipal principal) {
        return List.of("profile:read");
    }
}
