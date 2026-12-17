package io.ddd4j.quarkus.sample.auth.common;

import jakarta.inject.Singleton;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** 仅用于本地演示已确认的身份。Shiro 只注册 Realm 中预设的两个账号。 */
@Singleton
public class DemoMembers implements SessionMembers {

    private final Map<String, String> credentials = Map.of(
            "alice", UUID.randomUUID().toString(),
            "bob", UUID.randomUUID().toString());

    /** 创建轻量示例的固定授权数据。 */
    public DemoMembers() {
    }

    @Override
    public String role(String name) {
        return "user";
    }

    @Override
    public List<String> permissions(String name) {
        return List.of("profile:read");
    }

    @Override
    public Optional<String> credential(String name) {
        return Optional.ofNullable(credentials.get(name));
    }
}
