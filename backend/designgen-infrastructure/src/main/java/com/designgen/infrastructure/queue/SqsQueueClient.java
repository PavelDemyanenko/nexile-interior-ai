package com.designgen.infrastructure.queue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "queue.provider", havingValue = "yandex-mq")
public class SqsQueueClient implements QueueClient {

    private final SqsClient sqsClient;
    private final ObjectMapper objectMapper;

    @org.springframework.beans.factory.annotation.Value("${queue.visibility-timeout:300}")
    private int visibilityTimeout;

    private final ConcurrentHashMap<String, String> queueUrlCache = new ConcurrentHashMap<>();

    @Override
    public void send(String queueName, Object message) {
        sendWithDelay(queueName, message, 0);
    }

    @Override
    public void sendWithDelay(String queueName, Object message, int delaySeconds) {
        log.info("SQS send: queue={}, delay={}s", queueName, delaySeconds);
        try {
            String body = objectMapper.writeValueAsString(message);
            sqsClient.sendMessage(SendMessageRequest.builder()
                    .queueUrl(resolveQueueUrl(queueName))
                    .messageBody(body)
                    .delaySeconds(Math.max(0, Math.min(delaySeconds, 900)))
                    .build());
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize message", e);
            throw new RuntimeException("Failed to send message", e);
        }
    }

    @Override
    public <T> ReceivedMessage<T> receive(String queueName, Class<T> messageType) {
        log.debug("SQS receive: queue={}", queueName);
        var response = sqsClient.receiveMessage(ReceiveMessageRequest.builder()
                .queueUrl(resolveQueueUrl(queueName))
                .maxNumberOfMessages(1)
                .waitTimeSeconds(20)
                .visibilityTimeout(visibilityTimeout)
                .build());

        if (response.messages().isEmpty()) {
            return null;
        }

        Message message = response.messages().get(0);
        try {
            T payload = objectMapper.readValue(message.body(), messageType);
            return new ReceivedMessage<>(payload, message.receiptHandle());
        } catch (JsonProcessingException e) {
            log.error("Failed to deserialize message, deleting poison pill", e);
            delete(queueName, message.receiptHandle());
            return null;
        }
    }

    @Override
    public <T> List<ReceivedMessage<T>> receiveBatch(String queueName, Class<T> messageType, int maxMessages) {
        int n = Math.max(1, Math.min(maxMessages, 10));
        log.debug("SQS receiveBatch: queue={}, max={}", queueName, n);
        var response = sqsClient.receiveMessage(ReceiveMessageRequest.builder()
                .queueUrl(resolveQueueUrl(queueName))
                .maxNumberOfMessages(n)
                .waitTimeSeconds(20)
                .visibilityTimeout(visibilityTimeout)
                .build());

        List<ReceivedMessage<T>> results = new ArrayList<>();
        for (Message message : response.messages()) {
            try {
                T payload = objectMapper.readValue(message.body(), messageType);
                results.add(new ReceivedMessage<>(payload, message.receiptHandle()));
            } catch (JsonProcessingException e) {
                log.error("Failed to deserialize message, deleting poison pill", e);
                delete(queueName, message.receiptHandle());
            }
        }
        return results;
    }

    @Override
    public void delete(String queueName, String receiptHandle) {
        log.debug("SQS delete: queue={}, receiptHandle={}", queueName, receiptHandle);
        sqsClient.deleteMessage(DeleteMessageRequest.builder()
                .queueUrl(resolveQueueUrl(queueName))
                .receiptHandle(receiptHandle)
                .build());
    }

    private String resolveQueueUrl(String queueName) {
        return queueUrlCache.computeIfAbsent(queueName, name -> {
            var response = sqsClient.getQueueUrl(builder -> builder.queueName(name));
            log.info("Resolved SQS queue URL: {} -> {}", name, response.queueUrl());
            return response.queueUrl();
        });
    }
}
