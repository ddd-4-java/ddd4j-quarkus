package io.ddd4j.quarkus.mq.testcontainers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 Docker 故障直接导致验收失败，避免容器测试被 JUnit 记为已跳过。
 */
class Ddd4jQuarkusTestContainersExtensionTest {

    @Test
    void shouldFailWhenDockerIsUnavailable() {
        Ddd4jQuarkusTestContainersExtension extension = new Ddd4jQuarkusTestContainersExtension(() -> false);

        assertThatThrownBy(() -> extension.evaluateExecutionCondition(null))
                .isInstanceOf(ExtensionConfigurationException.class)
                .hasMessageContaining("Docker daemon not reachable");
    }

    @Test
    void shouldRunWhenDockerIsAvailable() {
        Ddd4jQuarkusTestContainersExtension extension = new Ddd4jQuarkusTestContainersExtension(() -> true);

        assertThat(extension.evaluateExecutionCondition(null).isDisabled()).isFalse();
    }
}
