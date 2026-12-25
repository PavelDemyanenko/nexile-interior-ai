package com.designgen.infrastructure.queue.producer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.GenerationMode;
import com.designgen.infrastructure.queue.QueueClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class TaskProducer {

    private final QueueClient queueClient;

    @Value("${design.task.queue:design.queue}")
    private String queueName;

    @Value("${design.task.relax-queue:designgen-relax-queue}")
    private String relaxQueueName;

    public void sendTask(TaskCreatedEvent event) {
        String targetQueue = isRelaxMode(event.getMode()) ? relaxQueueName : queueName;
        log.info("Sending task event: taskId={}, queue={}", event.getTaskId(), targetQueue);
        queueClient.send(targetQueue, event);
    }

    private boolean isRelaxMode(GenerationMode mode) {
        return GenerationMode.RELAX == mode;
    }
}