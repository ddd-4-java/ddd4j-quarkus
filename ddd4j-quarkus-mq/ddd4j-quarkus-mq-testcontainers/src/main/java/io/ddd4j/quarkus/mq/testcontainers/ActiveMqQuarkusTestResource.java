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

    /** 供容器实例化 ActiveMqQuarkusTestResource。 */
    public ActiveMqQuarkusTestResource() {
    }

    // 测试镜像来源: https://testcontainers.com/modules/artemis/
    // 已钉版 2.33.0-alpine（本任务前即为固定标签，无浮动标签风险；官方第一方容器 ArtemisContainer）
    private static final DockerImageName IMAGE = DockerImageName.parse("apache/activemq-artemis:2.33.0-alpine");
    private static final String USERNAME = "artemis";
    private static final String PASSWORD = "artemis";

    private ArtemisContainer container;

    @Override
    protected GenericContainer<?> container() {
        container = createArtemisContainer();
        return container;
    }

    /**
     * 在 Quarkus 资源和独立客户端测试中使用同一镜像和消息存储配置。
     * 默认写入容器磁盘，仅显式设置 {@code ddd4j.test.activemq.tmpfs=true} 时使用内存文件系统。
     *
     * @return 尚未启动的 Artemis 容器，由调用者管理其生命周期
     */
    public static ArtemisContainer createArtemisContainer() {
        ArtemisContainer broker = new ArtemisContainer(IMAGE)
                .withUser(USERNAME)
                .withPassword(PASSWORD);
        // 共享磁盘不足时可隔离一次性消息目录。镜像的 artemis 用户为 UID 1001。
        if (Boolean.getBoolean("ddd4j.test.activemq.tmpfs")) {
            broker.withTmpFs(Map.of("/var/lib/artemis-instance/data", "rw,size=512m,uid=1001,mode=0700"));
        }
        return broker;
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
