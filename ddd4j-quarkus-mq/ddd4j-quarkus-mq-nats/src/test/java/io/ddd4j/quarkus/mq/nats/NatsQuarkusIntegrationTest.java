package io.ddd4j.quarkus.mq.nats;

import io.ddd4j.mq.MQClient;
import io.ddd4j.mq.MQProperties;
import io.ddd4j.mq.event.MQEventSerialization;
import io.ddd4j.mq.message.MessageHeaders;
import io.ddd4j.mq.nats.NatsProperties;
import io.ddd4j.quarkus.mq.testcontainers.AbstractMqQuarkusIntegrationTest;
import io.ddd4j.quarkus.mq.testcontainers.JunitJupiterQuarkusTestContainers;
import io.ddd4j.quarkus.mq.testcontainers.NatsQuarkusTestResource;
import io.nats.client.Connection;
import io.nats.client.JetStreamManagement;
import io.nats.client.Nats;
import io.nats.client.api.MessageInfo;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * nats MQ 集成测试。
 *
 * <p>验证：
 * <ul>
 *   <li>{@link MQClient} Bean 被 CDI 正确解析，且 impl() = "nats"</li>
 *   <li>{@link MQProperties} Bean 存在且 broker = "NATS"</li>
 *   <li>{@link MQEventSerialization} Bean 存在且可注入</li>
 *   <li>端到端：{@code OrderCreatedEvent.publish()} → NATS JetStream 容器与当前测试独占 stream
 *       → {@code @MQEventListener} 监听器收到事件
 *       （继承 {@link AbstractMqQuarkusIntegrationTest} round-trip 骨架）</li>
 * </ul>
 *
 * <p>测试使用内嵌 {@link NatsTestResource}（委托 {@link NatsQuarkusTestResource} 的 start/stop）启动对应容器，
 * 并通过 {@code @QuarkusTestResource} 自动注入连接信息到 Quarkus 运行时。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@QuarkusTest
@QuarkusTestResource(NatsQuarkusIntegrationTest.NatsTestResource.class)
@JunitJupiterQuarkusTestContainers
class NatsQuarkusIntegrationTest extends AbstractMqQuarkusIntegrationTest<NatsProperties> {

    @Inject
    NatsProperties natsProperties;

    @Override
    protected NatsProperties mqPropertiesExtension() {
        return natsProperties;
    }

    @Override
    protected void applyContainerProperties(NatsProperties properties) {
        properties.setServers(config("ddd4j.mq.nats.servers"));
    }

    @Test
    void shouldInjectMQClient() {
        Assertions.assertThat(mqClient).isNotNull();
        Assertions.assertThat(mqClient.impl()).isEqualTo("nats");
    }

    @Test
    void shouldInjectMQProperties() {
        Assertions.assertThat(mqProperties).isNotNull();
        Assertions.assertThat(mqProperties.isEnabled()).isTrue();
        Assertions.assertThat(mqProperties.getBroker()).isEqualTo("NATS");
    }

    @Test
    void shouldInjectSerialization() {
        Assertions.assertThat(serialization).isNotNull();
        // 验证序列化 round-trip
        String json = serialization.serialize(Map.of("key", "value"));
        Assertions.assertThat(json).contains("key");
    }

    /**
     * 校验监听器消费的订单内容，并直接在 JetStream 核对主题与标签头。
     */
    @Test
    void shouldPublishAndConsumeOrderCreatedEventEndToEnd() throws Exception {
        Assertions.assertThat(natsProperties.isJetStreamRequired()).isTrue();
        runOrderCreatedRoundTrip();
        try (Connection connection = Nats.connect(config("ddd4j.mq.nats.servers"))) {
            JetStreamManagement streams = connection.jetStreamManagement();
            List<String> names = streams.getStreamNames(TOPIC);
            Assertions.assertThat(names).hasSize(1);
            MessageInfo stored = streams.getLastMessage(names.get(0), TOPIC);
            Assertions.assertThat(stored.getSubject()).isEqualTo(TOPIC);
            Assertions.assertThat(stored.getHeaders().getFirst(MessageHeaders.HEADER_DESTINATION_TAG)).isEqualTo(TAG);
        }
    }

    /**
     * nats testcontainers resource for Quarkus：委托共享 fixture {@link NatsQuarkusTestResource}。
     */
    public static class NatsTestResource implements QuarkusTestResourceLifecycleManager {

        // NatsMQClient 按 topic 订阅，tag 由消息头传递并在消费端匹配。
        private final NatsQuarkusTestResource fixture = NatsQuarkusTestResource.withRunScopedStream(
                "DDD4J_NATS_IT_", List.of(TOPIC));

        @Override
        public Map<String, String> start() {
            Map<String, String> props = new HashMap<>(fixture.start());
            props.put("ddd4j.mq.enabled", "true");
            return props;
        }

        @Override
        public void stop() {
            fixture.stop();
        }
    }
}
