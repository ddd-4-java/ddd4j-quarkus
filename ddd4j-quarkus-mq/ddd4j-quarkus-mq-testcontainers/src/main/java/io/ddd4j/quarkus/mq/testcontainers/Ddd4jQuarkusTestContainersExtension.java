package io.ddd4j.quarkus.mq.testcontainers;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.testcontainers.DockerClientFactory;

import java.io.IOException;
import java.util.Objects;
import java.util.ServiceConfigurationError;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * 在 Quarkus 启动测试资源之前确认 Docker 守护进程可达，探测失败时中止并报告测试错误。
 *
 * <p>Quarkus 测试可能由不同的类加载器加载 Docker 客户端及其提供器。
 * 优先执行 {@code docker info}，仅在 CLI 无法启动时借助 Testcontainers 探测远程守护进程。
 * 每个类加载器只探测一次，容器启动和业务回环仍由实际测试验证。
 *
 * @see JunitJupiterQuarkusTestContainers
 */
public class Ddd4jQuarkusTestContainersExtension implements ExecutionCondition {

    private static volatile Boolean dockerAvailable;
    private static volatile String failureMessage;

    private final BooleanSupplier availability;

    /**
     * 使用本机 Docker 探测器。
     */
    public Ddd4jQuarkusTestContainersExtension() {
        this(Ddd4jQuarkusTestContainersExtension::dockerAvailable);
    }

    Ddd4jQuarkusTestContainersExtension(BooleanSupplier availability) {
        this.availability = Objects.requireNonNull(availability, "availability");
    }

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        if (!availability.getAsBoolean()) {
            String detail = failureMessage;
            throw new ExtensionConfigurationException("Docker daemon not reachable"
                    + (Objects.isNull(detail) ? "" : ": " + detail));
        }
        return ConditionEvaluationResult.enabled("Docker daemon reachable");
    }

    static boolean dockerAvailable() {
        Boolean cached = dockerAvailable;
        if (Objects.nonNull(cached)) {
            return cached;
        }
        synchronized (Ddd4jQuarkusTestContainersExtension.class) {
            if (Objects.isNull(dockerAvailable)) {
                dockerAvailable = probe();
            }
            return dockerAvailable;
        }
    }

    private static boolean probe() {
        Process process = null;
        try {
            process = new ProcessBuilder("docker", "info")
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                failureMessage = "docker info timed out after 10s";
                return false;
            }
            if (process.exitValue() == 0) {
                return true;
            }
            failureMessage = "docker info exited non-zero";
            return false;
        } catch (IOException cliMissing) {
            try {
                DockerClientFactory.instance().client();
                return true;
            } catch (RuntimeException | ServiceConfigurationError | LinkageError failure) {
                // 禁止将 Docker 主机 URI、认证配置或进程输出复制到测试报告。
                failureMessage = "Testcontainers probe failed (" + failure.getClass().getSimpleName() + ")";
                return false;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            failureMessage = "docker info interrupted";
            return false;
        } finally {
            if (Objects.nonNull(process)) {
                process.destroy();
            }
        }
    }
}
