package io.ddd4j.quarkus.mq.testcontainers;

import org.testcontainers.activemq.ArtemisContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.util.Map;

/**
 * ActiveMQ Artemis testcontainers fixture for Quarkus tests.
 *
 * <p>镜像：{@code apache/activemq-artemis:2.33.0-alpine}。<b>协议注意</b>：主仓
 * {@code ddd4j-mq-activemq} 客户端是 {@code artemis-jakarta-client}（CORE 协议，61616），
 * 旧版 fixture 误用 {@code apache/activemq-classic}（OpenWire 协议）导致客户端无法连接，
 * 现已对齐 artemis 镜像。默认凭证 {@code artemis/artemis}（{@code ARTEMIS_USER} /
 * {@code ARTEMIS_PASSWORD}），Web 控制台 8161。
 * 暴露属性：{@code ddd4j.mq.activemq.broker-url}（{@code tcp://host:61616}）及
 * host/port/username/password 分量。
 */
public class ActiveMqQuarkusTestResource extends AbstractTestContainerFixture {

    /**
     * 无参构造函数。
     */
    public ActiveMqQuarkusTestResource() {
    }

    private static final DockerImageName IMAGE = DockerImageName.parse("apache/activemq-artemis:2.33.0-alpine");
    private static final String USERNAME = "artemis";
    private static final String PASSWORD = "artemis";

    private ArtemisContainer container;

    @Override
    protected GenericContainer<?> container() {
        container = new ArtemisContainer(IMAGE)
                .withUser(USERNAME)
                .withPassword(PASSWORD);
        // 共享磁盘不足时可隔离一次性消息目录。镜像的 artemis 用户为 UID 1001。
        if (Boolean.getBoolean("ddd4j.test.activemq.tmpfs")) {
            container.withTmpFs(Map.of("/var/lib/artemis-instance/data", "rw,size=512m,uid=1001,mode=0700"));
        }
        return container;
    }

    @Override
    protected DockerImageName dockerImageName() {
        return IMAGE;
    }

    @Override
    protected Map<String, String> exposedProperties() {
        return Map.of(
                "ddd4j.mq.activemq.broker-url", container.getBrokerUrl(),
                "ddd4j.mq.activemq.host", container.getHost(),
                "ddd4j.mq.activemq.port", String.valueOf(container.getMappedPort(61616)),
                "ddd4j.mq.activemq.username", USERNAME,
                "ddd4j.mq.activemq.password", PASSWORD,
                "ddd4j.mq.broker", "ACTIVEMQ"
        );
    }
}
