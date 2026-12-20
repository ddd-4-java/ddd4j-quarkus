package io.ddd4j.quarkus.mq.testcontainers;

import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Quarkus 集成测试在启动资源前检查 Docker，探测失败时报告测试错误。
 *
 * <p>用法（与 {@code @QuarkusTest}、{@code @QuarkusTestResource} 同用）：
 * <pre>{@code
 * @QuarkusTest
 * @QuarkusTestResource(RabbitMqQuarkusIntegrationTest.RabbitMqTestResource.class)
 * @JunitJupiterQuarkusTestContainers
 * class RabbitMqQuarkusIntegrationTest extends AbstractMqQuarkusIntegrationTest<RabbitMQProperties> { ... }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@ExtendWith(Ddd4jQuarkusTestContainersExtension.class)
public @interface JunitJupiterQuarkusTestContainers {
}
