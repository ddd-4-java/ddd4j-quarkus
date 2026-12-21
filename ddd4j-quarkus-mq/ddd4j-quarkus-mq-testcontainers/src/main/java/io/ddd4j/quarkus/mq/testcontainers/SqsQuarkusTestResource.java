package io.ddd4j.quarkus.mq.testcontainers;

import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;

import java.io.IOException;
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
        container = new SqsContainer()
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

    /**
     * LocalStack 的入口在脚本文件出现时立即执行它。先写到同一目录的临时文件，
     * 完成后再原子改名，避免 Linux 在文件仍被写入时拒绝执行。
     */
    private static final class SqsContainer extends LocalStackContainer {

        private static final String START_SCRIPT = "/testcontainers_start.sh";

        private SqsContainer() {
            super(IMAGE);
        }

        @Override
        public void copyFileToContainer(Transferable file, String destination) {
            if (!START_SCRIPT.equals(destination)) {
                super.copyFileToContainer(file, destination);
                return;
            }
            String pending = START_SCRIPT + ".pending";
            super.copyFileToContainer(file, pending);
            try {
                ExecResult result = execInContainer("mv", pending, START_SCRIPT);
                if (result.getExitCode() != 0) {
                    throw new IllegalStateException("LocalStack startup script rename failed: " + result.getStderr());
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("LocalStack startup interrupted", ex);
            } catch (IOException ex) {
                throw new IllegalStateException("Cannot publish LocalStack startup script", ex);
            }
        }
    }
}
