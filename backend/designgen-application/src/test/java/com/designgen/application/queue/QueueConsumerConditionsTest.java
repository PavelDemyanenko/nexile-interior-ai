package com.designgen.application.queue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.concurrent.Executor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.designgen.application.service.BatchCompletionService;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.infrastructure.queue.QueueClient;

@DisplayName("Queue consumers: which beans exist for which flags")
class QueueConsumerConditionsTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(SqsTaskConsumer.class, RelaxTaskConsumer.class, BatchFallbackScheduler.class)
            .withBean(QueueClient.class, () -> mock(QueueClient.class))
            .withBean(TaskHandler.class, () -> mock(TaskHandler.class))
            .withBean(BatchAggregator.class, () -> mock(BatchAggregator.class))
            .withBean("taskExecutor", Executor.class, () -> Runnable::run)
            .withBean(TaskRepository.class, () -> mock(TaskRepository.class))
            .withBean(ImageGenerationTool.class, () -> mock(ImageGenerationTool.class))
            .withBean(BatchCompletionService.class, () -> mock(BatchCompletionService.class));

    @Test
    @DisplayName("consumer on, relax off: only the main-queue consumer runs")
    void mainConsumerOnlyWhenRelaxDisabled() {
        runner.withPropertyValues("queue.consumer.enabled=true", "queue.relax.enabled=false", "queue.provider=yandex-mq")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SqsTaskConsumer.class);
                    assertThat(context).doesNotHaveBean(RelaxTaskConsumer.class);
                    assertThat(context).doesNotHaveBean(BatchFallbackScheduler.class);
                });
    }

    @Test
    @DisplayName("relax flag defaults to on: the old worker deployment is unchanged")
    void relaxDefaultsToOn() {
        runner.withPropertyValues("queue.consumer.enabled=true", "queue.provider=yandex-mq").run(context -> {
            assertThat(context).hasSingleBean(SqsTaskConsumer.class);
            assertThat(context).hasSingleBean(RelaxTaskConsumer.class);
            assertThat(context).hasSingleBean(BatchFallbackScheduler.class);
        });
    }

    @Test
    @DisplayName("consumer off: nothing polls")
    void consumerOff() {
        runner.withPropertyValues("queue.consumer.enabled=false").run(context -> {
            assertThat(context).doesNotHaveBean(SqsTaskConsumer.class);
            assertThat(context).doesNotHaveBean(RelaxTaskConsumer.class);
        });
    }
}
