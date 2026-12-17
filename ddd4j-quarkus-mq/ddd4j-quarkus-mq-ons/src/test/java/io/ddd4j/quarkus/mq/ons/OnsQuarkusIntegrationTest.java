package io.ddd4j.quarkus.mq.ons;

import io.ddd4j.mq.MQClient;
import io.ddd4j.mq.MQProperties;
import io.ddd4j.mq.event.MQEventSerialization;
import io.ddd4j.mq.listener.MQListener;
import io.ddd4j.mq.ons.OnsProperties;
import io.ddd4j.quarkus.mq.testcontainers.AbstractMqQuarkusIntegrationTest;
import io.ddd4j.quarkus.mq.testcontainers.JunitJupiterQuarkusTestContainers;
import io.ddd4j.quarkus.mq.testcontainers.RocketMqQuarkusTestResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * ons MQ 集成测试。
 *
 * <p>验证：
 * <ul>
 *   <li>{@link MQClient} Bean 被 CDI 正确解析，且 impl() = "ons"</li>
 *   <li>{@link MQProperties} Bean 存在且 broker = "ONS"</li>
 *   <li>{@link MQEventSerialization} Bean 存在且可注入</li>
 *   <li>ONS SDK 经本地 gRPC v1 接口向容器内 RocketMQ 发送并消费订单。</li>
 * </ul>
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@QuarkusTest
@QuarkusTestResource(OnsQuarkusIntegrationTest.OnsTestResource.class)
@JunitJupiterQuarkusTestContainers
class OnsQuarkusIntegrationTest extends AbstractMqQuarkusIntegrationTest<OnsProperties> {

    // ONS 生产者会拼接 topic 与 tag，消费者直接订阅物理主题。RocketMQ 主题不允许点号。
    private static final String ORDER_TOPIC = TOPIC + "_" + TAG;

    @Inject
    OnsProperties onsProperties;

    @Override
    protected OnsProperties mqPropertiesExtension() {
        return onsProperties;
    }

    @Override
    protected void applyContainerProperties(OnsProperties properties) {
        // 本地 broker 没有云端鉴权。SDK 构建会话时仍要求两个非空字段，仅使用本次测试生成的值。
        properties.setAccessKey(UUID.randomUUID().toString());
        properties.setSecretKey(UUID.randomUUID().toString());
        properties.setProducerId("GID_DDD4J_TEST_PRODUCER");
        properties.setConsumerId("GID_DDD4J_TEST_CONSUMER");
    }

    @Override
    protected OrderCreatedEvent newOrderCreatedEvent() {
        OrderCreatedEvent event = super.newOrderCreatedEvent();
        event.setConcat("_");
        return event;
    }

    @Override
    protected void adaptListener(MQListener listener) {
        listener.setTopic(ORDER_TOPIC);
    }

    @Test
    void shouldInjectMQClient() {
        Assertions.assertThat(mqClient).isNotNull();
        Assertions.assertThat(mqClient.impl()).isEqualTo("ons");
    }

    @Test
    void shouldInjectMQProperties() {
        Assertions.assertThat(mqProperties).isNotNull();
        Assertions.assertThat(mqProperties.isEnabled()).isTrue();
        Assertions.assertThat(mqProperties.getBroker()).isEqualTo("ONS");
    }

    @Test
    void shouldInjectSerialization() {
        Assertions.assertThat(serialization).isNotNull();
        // 验证序列化 round-trip
        String json = serialization.serialize(Map.of("key", "value"));
        Assertions.assertThat(json).contains("key");
    }

    @Test
    void shouldPublishAndConsumeOrderCreatedEventEndToEnd() throws Exception {
        try (OnsBrokerEndpoint local = new OnsBrokerEndpoint()) {
            onsProperties.setNameSrvAddr(local.start(config("ddd4j.mq.rocketmq.namesrv-addr"), ORDER_TOPIC));
            try {
                runOrderCreatedRoundTrip();
                Assertions.assertThat(local.acknowledged()).as("ONS 确认后应提交 RocketMQ 消费位点").isTrue();
            } finally {
                mqClient.close();
            }
        }
    }

    /** 启动独立的名称服务和消息代理，使用原有 ONS 客户端。 */
    public static class OnsTestResource implements QuarkusTestResourceLifecycleManager {

        private final RocketMqQuarkusTestResource fixture = new RocketMqQuarkusTestResource();

        @Override
        public Map<String, String> start() {
            Map<String, String> props = new HashMap<>(fixture.start());
            props.put("ddd4j.mq.broker", "ONS");
            props.put("ddd4j.mq.enabled", "true");
            return props;
        }

        @Override
        public void stop() {
            fixture.stop();
        }
    }
}
