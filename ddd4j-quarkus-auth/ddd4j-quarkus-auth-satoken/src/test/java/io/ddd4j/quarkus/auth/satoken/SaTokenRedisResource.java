package io.ddd4j.quarkus.auth.satoken;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;

/** 为 Sa-Token 的 HTTP 测试提供真实 Redis，仅回收本次测试自己启动的容器。 */
public final class SaTokenRedisResource implements QuarkusTestResourceLifecycleManager {

    static final String ADDRESS = "ddd4j.test.redis.address";
    private static final int REDIS_PORT = 6379;
    private GenericContainer<?> redis;

    @Override
    public Map<String, String> start() {
        String configuredPort = System.getProperty("ddd4j.test.redis.port");
        if (Objects.nonNull(configuredPort)) {
            int port = Integer.parseInt(configuredPort);
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("ddd4j.test.redis.port 必须在 1 到 65535 之间");
            }
            return Map.of(ADDRESS, "redis://127.0.0.1:" + port);
        }

        redis = new GenericContainer<>(DockerImageName.parse("redis:7.4.11-alpine"))
                .withExposedPorts(REDIS_PORT)
                .waitingFor(Wait.forSuccessfulCommand("redis-cli ping | grep -q PONG")
                        .withStartupTimeout(Duration.ofMinutes(1)));
        try {
            redis.start();
            return Map.of(ADDRESS, "redis://" + redis.getHost() + ":" + redis.getMappedPort(REDIS_PORT));
        } catch (RuntimeException failure) {
            stop();
            throw failure;
        }
    }

    @Override
    public void stop() {
        if (Objects.nonNull(redis)) {
            redis.stop();
            redis = null;
        }
    }
}
