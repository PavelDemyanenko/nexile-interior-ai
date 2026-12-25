package com.designgen.infrastructure.queue;

import java.util.Collections;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@ConditionalOnProperty(name = "queue.provider", havingValue = "mock")
public class NoOpQueueClient implements QueueClient {

    @Override
    public void send(String queueName, Object message) {
        log.debug("NoOp queue send: queue={}, message={}", queueName, message);
    }

    @Override
    public void sendWithDelay(String queueName, Object message, int delaySeconds) {
        log.debug("NoOp queue sendWithDelay: queue={}, delay={}s, message={}", queueName, delaySeconds, message);
    }

    @Override
    public <T> ReceivedMessage<T> receive(String queueName, Class<T> messageType) {
        log.debug("NoOp queue receive: queue={}", queueName);
        return null;
    }

    @Override
    public <T> List<ReceivedMessage<T>> receiveBatch(String queueName, Class<T> messageType, int maxMessages) {
        log.debug("NoOp queue receiveBatch: queue={}, max={}", queueName, maxMessages);
        return Collections.emptyList();
    }

    @Override
    public void delete(String queueName, String receiptHandle) {
        log.debug("NoOp queue delete: queue={}", queueName);
    }
}
