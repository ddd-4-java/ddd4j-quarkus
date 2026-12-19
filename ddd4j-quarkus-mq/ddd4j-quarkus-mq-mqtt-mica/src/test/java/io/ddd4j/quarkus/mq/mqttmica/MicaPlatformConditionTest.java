package io.ddd4j.quarkus.mq.mqttmica;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIf;

import static org.assertj.core.api.Assertions.assertThat;

class MicaPlatformConditionTest {

    @Test
    void recognizesMacArm64WithoutDisablingRoundTrip() throws NoSuchMethodException {
        assertThat(MicaMqttQuarkusIntegrationTest.isMacArm64("Mac OS X", "aarch64")).isTrue();
        assertThat(MicaMqttQuarkusIntegrationTest.isMacArm64("Mac OS X", "arm64")).isTrue();
        assertThat(MicaMqttQuarkusIntegrationTest.isMacArm64("Linux", "aarch64")).isFalse();
        assertThat(MicaMqttQuarkusIntegrationTest.isMacArm64("Mac OS X", "x86_64")).isFalse();
        assertThat(MicaMqttQuarkusIntegrationTest.isMacArm64(null, null)).isFalse();
        assertThat(MicaMqttQuarkusIntegrationTest.class
                .getDeclaredMethod("shouldPublishAndConsumeOrderCreatedEventEndToEnd")
                .isAnnotationPresent(DisabledIf.class)).isFalse();
        assertThat(MicaMqttContainerClientIntegrationTest.class
                .getDeclaredMethod("shouldPublishAndConsumeEventThroughRealMicaMqttContainer")
                .isAnnotationPresent(DisabledIf.class)).isFalse();
    }
}
