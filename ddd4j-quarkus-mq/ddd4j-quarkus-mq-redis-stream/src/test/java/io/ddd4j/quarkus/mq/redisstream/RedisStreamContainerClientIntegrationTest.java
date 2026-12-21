package io.ddd4j.quarkus.mq.redisstream;

import io.ddd4j.core.context.BaseContext;
import io.ddd4j.mq.MQClient;
import io.ddd4j.mq.annotation.MQEventListener;
import io.ddd4j.mq.event.MQEvent;
import io.ddd4j.mq.listener.MQListener;
import io.ddd4j.mq.redisstream.RedisStreamMQClient;
import io.ddd4j.mq.redisstream.RedisStreamMQProperties;
import io.ddd4j.mq.serialization.JsonMQEventSerialization;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.RedisClient;
import redis.clients.jedis.RedisProtocol;
import redis.clients.jedis.StreamEntryID;
import redis.clients.jedis.UnifiedJedis;
import redis.clients.jedis.providers.PooledConnectionProvider;

import java.lang.reflect.Method;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * redis-stream MQ 客户端级端到端集成测试（Testcontainers，纯 JUnit 手动装配）。
 *
 * <p>覆盖：真实 Redis Stream 上的 {@code MQClient#init} → {@code MQEvent.publish()} →
 * XADD stream key 路由（{@code order:created}，tag 经 {@code ddd4jTag} 字段走应用层
 * {@code TagMatcher} 过滤）→ 消费组 {@code XREADGROUP} → {@code @MQEventListener}
 * 监听器 → JSON 反序列化全链路，并断言 {@code init} 把生产者注册到 {@link BaseContext}
 * （key = {@link MQClient#impl()}）的装配契约。
 * Docker 不可用时测试失败。
 *
 * <p>与 {@link RedisStreamQuarkusIntegrationTest}（{@code @QuarkusTest} + Arc 装配）互补：
 * 本测试不启动 Quarkus runtime，直接构造 {@link RedisStreamMQProperties} /
 * {@link RedisStreamMQClient} 手动 {@code init}，对齐 ddd4j-boot 同款客户端级集成测试
 * （照抄其已验证的容器方案）。
 *
 * <p><b>Redis Stream 差异</b>：stream key 走默认拼接符 {@code :}（即 {@code order:created}），
 * 无 broker 端 selector，tag 经 {@code ddd4jTag} 字段应用层过滤；消费组由注解
 * {@code group} 提供（{@code autoCreateGroup=true} 时 {@code xgroupCreate} 自动建组），
 * 守护线程 {@code XREADGROUP} 轮询——group 必须非空，否则建组失败。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@Testcontainers
class RedisStreamContainerClientIntegrationTest {

    /** round-trip 断言用 topic/tag（stream key = topic + ":" + tag）。 */
    private static final String TOPIC = "order";

    private static final String TAG = "created";
    private static final String STREAM = TOPIC + ":" + TAG;
    private static final String GROUP = "ddd4j-it";

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(
            // 测试镜像来源: https://testcontainers.com/modules/redis/
            DockerImageName.parse("redis:7.4.11-alpine"))
            .withExposedPorts(6379)
            .waitingFor(Wait.forListeningPort());

    @Test
    void shouldPublishAndConsumeEventThroughRealRedisStreamContainer() throws Exception {
        String url = "redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379);

        OrderCreatedListener listenerBean = new OrderCreatedListener();
        MQListener listener = listenerDefinition(listenerBean);

        // 客户端仍通过配置工厂分别创建并管理生产、消费连接。探针只观察实际 XACK 的返回值。
        RedisStreamMQProperties properties = new RedisStreamMQProperties() {
            @Override
            public UnifiedJedis newJedis() {
                return new AckProbe(URI.create(getUrl()), listenerBean);
            }
        };
        properties.setEnabled(true);
        properties.setBroker("redisStream");
        properties.setUrl(url);

        try (RedisClient redis = RedisClient.create(url);
             RedisStreamMQClient client = new RedisStreamMQClient(properties)) {
            client.init(List.of(listener), properties, new JsonMQEventSerialization(), null);

            // 装配契约：init 后生产者必须已注册到 BaseContext（key = impl()），否则 publish 只会 warn 后静默丢弃
            assertThat(client.impl()).isEqualTo("redisStream");
            Map<String, Consumer<MQEvent>> publishers = BaseContext.get(MQEvent.MQ_EVENT_PUBLISHER);
            assertThat(publishers).as("init 应把 Redis Stream 生产者注册到 BaseContext").isNotNull();
            assertThat(publishers).containsKey("redisStream");

            // initConsumer 同步建组。确认真实订阅已存在，随后才向该 Stream 发送事件。
            assertThat(redis.xinfoGroups(STREAM)).extracting(group -> group.getName()).contains(GROUP);

            OrderCreatedEvent sent = new OrderCreatedEvent();
            sent.setTopic(TOPIC);
            sent.setTag(TAG);
            sent.setOrderId("RS-001");
            sent.publish();

            assertThat(listenerBean.acknowledged.get(30, TimeUnit.SECONDS)).as("XACK 应确认订单记录").isEqualTo(1L);
            assertThat(redis.xpending(STREAM, GROUP).getTotal()).as("消费组不能遗留未确认记录").isZero();
            OrderCreatedEvent received = listenerBean.received;
            assertThat(received).as("事件应在超时内被监听器收到").isNotNull();
            assertThat(received.getOrderId()).isEqualTo("RS-001");
            assertThat(received.getTopic()).isEqualTo(TOPIC);
            assertThat(received.getTag()).isEqualTo(TAG);
            assertThat(received.getMsgId()).isEqualTo(sent.getMsgId());
        } finally {
            listenerBean.awaitConsumerExit();
        }
    }

    /** 从注解构建 {@link MQListener} 定义（与 {@code QuarkusMQListenerRegistrar} 扫描结果等价）。 */
    private static MQListener listenerDefinition(OrderCreatedListener bean) throws Exception {
        Method method = OrderCreatedListener.class.getDeclaredMethod("onOrderCreated", OrderCreatedEvent.class);
        return MQListener.of(bean, method, method.getAnnotation(MQEventListener.class));
    }

    /**
     * 观察实际 XACK 的返回值。只在监听器处理订单后暂停消费线程，过滤建组占位记录的确认。
     * 客户端关闭会中断其执行器。确认线程退出后再由 Testcontainers 释放容器。
     */
    private static final class AckProbe extends UnifiedJedis {
        private final OrderCreatedListener listener;

        private AckProbe(URI url, OrderCreatedListener listener) {
            super(new PooledConnectionProvider(new HostAndPort(url.getHost(), url.getPort())),
                    RedisProtocol.RESP2);
            this.listener = listener;
        }

        @Override
        public long xack(String key, String group, StreamEntryID... ids) {
            long count = super.xack(key, group, ids);
            if (STREAM.equals(key) && GROUP.equals(group) && Thread.currentThread() == listener.worker) {
                listener.acknowledged.complete(count);
                // 完成确认后等待 close 发出中断，防止循环重新进入下一轮阻塞读取。
                listener.clientClosed.orTimeout(30, TimeUnit.SECONDS).join();
            }
            return count;
        }
    }

    /** 真实业务回调记录执行线程，仅由该线程为本次订单完成消费确认。 */
    public static class OrderCreatedListener {

        private final CompletableFuture<Long> acknowledged = new CompletableFuture<>();
        private final CompletableFuture<Void> clientClosed = new CompletableFuture<>();
        private volatile OrderCreatedEvent received;
        private volatile Thread worker;

        @MQEventListener(topic = TOPIC, tags = TAG, group = GROUP)
        public void onOrderCreated(OrderCreatedEvent event) {
            received = event;
            worker = Thread.currentThread();
        }

        private void awaitConsumerExit() throws InterruptedException {
            clientClosed.complete(null);
            if (Objects.nonNull(worker)) {
                worker.join(TimeUnit.SECONDS.toMillis(10));
                assertThat(worker.isAlive()).as("Redis Stream 消费线程应在释放容器前退出").isFalse();
            }
        }
    }

    /** 订单创建事件（继承 {@link MQEvent}，含 no-arg 构造 + getter/setter 保证 JSON 反序列化）。 */
    public static class OrderCreatedEvent extends MQEvent {

        private static final long serialVersionUID = 1L;

        private String orderId;

        public String getOrderId() {
            return orderId;
        }

        public void setOrderId(String orderId) {
            this.orderId = orderId;
        }
    }
}
