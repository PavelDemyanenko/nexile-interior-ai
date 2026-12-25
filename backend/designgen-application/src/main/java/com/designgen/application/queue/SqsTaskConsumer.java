package com.designgen.application.queue;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.infrastructure.queue.QueueClient;
import com.designgen.infrastructure.queue.QueueClient.ReceivedMessage;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@ConditionalOnExpression("${queue.consumer.enabled:false} == true and '${queue.provider:yandex-mq}' == 'yandex-mq'")
public class SqsTaskConsumer {

    private final QueueClient queueClient;
    private final TaskHandler taskHandler;
    private final BatchAggregator batchAggregator;
    private final Executor taskExecutor;

    @Value("${design.task.queue:design.queue}")
    private String queueName;

    @Value("${queue.consumer.batch-size:10}")
    private int batchSize;

    public SqsTaskConsumer(
            QueueClient queueClient,
            TaskHandler taskHandler,
            BatchAggregator batchAggregator,
            @Qualifier("taskExecutor") Executor taskExecutor) {
        this.queueClient = queueClient;
        this.taskHandler = taskHandler;
        this.batchAggregator = batchAggregator;
        this.taskExecutor = taskExecutor;
    }

    @Scheduled(fixedDelayString = "${queue.consumer.poll-interval:1}", timeUnit = java.util.concurrent.TimeUnit.SECONDS)
    public void pollQueue() {
        try {
            List<ReceivedMessage<TaskCreatedEvent>> messages =
                    queueClient.receiveBatch(queueName, TaskCreatedEvent.class, batchSize);
            if (messages.isEmpty()) {
                batchAggregator.flushPending();
                return;
            }

            List<CompletableFuture<Void>> futures = messages.stream()
                    .map(msg -> CompletableFuture.runAsync(() -> {
                        try {
                            taskHandler.handleTask(msg.payload());
                            queueClient.delete(queueName, msg.receiptHandle());
                        } catch (Exception e) {
                            log.error("Failed to process task {}, message returns to queue", msg.payload().getTaskId(), e);
                        }
                    }, taskExecutor))
                    .toList();
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } catch (Exception e) {
            log.error("Error polling SQS queue", e);
        }
    }
}
