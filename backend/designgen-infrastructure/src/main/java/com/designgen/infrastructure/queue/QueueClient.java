package com.designgen.infrastructure.queue;

import java.util.List;

public interface QueueClient {

    record ReceivedMessage<T>(T payload, String receiptHandle) {}

    void send(String queueName, Object message);

    void sendWithDelay(String queueName, Object message, int delaySeconds);

    <T> ReceivedMessage<T> receive(String queueName, Class<T> messageType);

    <T> List<ReceivedMessage<T>> receiveBatch(String queueName, Class<T> messageType, int maxMessages);

    void delete(String queueName, String receiptHandle);
}
