package io.ddd4j.quarkus.mq.testcontainers;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;

import java.util.Map;

/**
 * AWS SQS (LocalStack) testcontainers fixture for Quarkus tests.
 *
 * <p>镜像：{@code localstack/localstack:3.8.0}（仅启用 sqs 服务，缩短启动时间）。
 * 暴露属性：{@code ddd4j.mq.sqs.endpoint}（{@code http://host:4566}），
 * 配合 {@code ddd4j.mq.sqs.region=us-east-1} 使用。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
public class SqsQuarkusTestResource extends AbstractTestContainerFixture {

    /** 供容器实例化 SqsQuarkusTestResource。 */
    public SqsQuarkusTestResource() {
    }

    // 测试镜像来源: https://testcontainers.com/modules/localstack/
    // 已钉版 3.8.0（本任务前即为固定标签；官方第一方容器 LocalStackContainer）
    private static final DockerImageName IMAGE = DockerImageName.parse("localstack/localstack:3.8.0");
    private LocalStackContainer container;

    @Override
    protected GenericContainer<?> container() {
        container = new LocalStackContainer(IMAGE)
                .withServices("sqs");
        return container;
    }

    @Override
    protected DockerImageName dockerImageName() {
        return IMAGE;
    }

    @Override
    protected Map<String, String> exposedProperties() {
        return Map.of(
                "ddd4j.mq.sqs.endpoint", container.getEndpoint().toString(),
                "ddd4j.mq.broker", "SQS"
        );
    }
}
