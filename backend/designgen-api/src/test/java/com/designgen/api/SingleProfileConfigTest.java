package com.designgen.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

@DisplayName("Profile `single`: API + queue consumer in one process")
class SingleProfileConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer());

    @Test
    @DisplayName("api,single serves HTTP AND consumes the queue, with Relax off")
    void apiPlusSingleEnablesConsumerAndDisablesRelax() {
        runner.withPropertyValues("spring.profiles.active=api,single").run(context -> {
            var env = context.getEnvironment();
            assertThat(env.getProperty("spring.main.web-application-type")).isEqualTo("servlet");
            assertThat(env.getProperty("queue.producer.enabled")).isEqualTo("true");
            assertThat(env.getProperty("queue.consumer.enabled")).isEqualTo("true");
            assertThat(env.getProperty("queue.relax.enabled")).isEqualTo("false");
        });
    }

    @Test
    @DisplayName("plain api keeps the consumer off (the split deployment is unchanged)")
    void plainApiHasNoConsumer() {
        runner.withPropertyValues("spring.profiles.active=api").run(context ->
                assertThat(context.getEnvironment().getProperty("queue.consumer.enabled")).isEqualTo("false"));
    }
}
