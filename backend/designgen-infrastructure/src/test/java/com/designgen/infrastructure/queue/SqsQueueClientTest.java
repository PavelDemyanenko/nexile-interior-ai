package com.designgen.infrastructure.queue;

import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.GenerationMode;
import com.designgen.infrastructure.queue.QueueClient.ReceivedMessage;
import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("SqsQueueClient unit tests")
class SqsQueueClientTest {

    @Mock
    private SqsClient sqsClient;

    private SqsQueueClient client;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        client = new SqsQueueClient(sqsClient, objectMapper);
        when(sqsClient.getQueueUrl(any(Consumer.class)))
                .thenReturn(GetQueueUrlResponse.builder()
                        .queueUrl("http://localhost:4566/000000000000/test-queue")
                        .build());
    }

    private TaskCreatedEvent buildEvent() {
        return TaskCreatedEvent.builder()
                .taskId("task-123")
                .userId("user-1")
                .mode(GenerationMode.FAST)
                .build();
    }

    @Test
    @DisplayName("send should serialize message and call SQS")
    void sendShouldSerializeAndCallSqs() {
        TaskCreatedEvent event = buildEvent();

        client.send("test-queue", event);

        ArgumentCaptor<SendMessageRequest> captor = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqsClient).sendMessage(captor.capture());
        SendMessageRequest req = captor.getValue();
        assertThat(req.queueUrl()).isEqualTo("http://localhost:4566/000000000000/test-queue");
        assertThat(req.messageBody()).contains("task-123");
        assertThat(req.delaySeconds()).isEqualTo(0);
    }

    @Test
    @DisplayName("sendWithDelay should clamp delay to 0-900")
    void sendWithDelayShouldClampDelay() {
        client.sendWithDelay("test-queue", "msg", 5000);

        ArgumentCaptor<SendMessageRequest> captor = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqsClient).sendMessage(captor.capture());
        assertThat(captor.getValue().delaySeconds()).isEqualTo(900);
    }

    @Test
    @DisplayName("sendWithDelay with negative delay should clamp to 0")
    void sendWithDelayNegativeShouldClampToZero() {
        client.sendWithDelay("test-queue", "msg", -5);

        ArgumentCaptor<SendMessageRequest> captor = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqsClient).sendMessage(captor.capture());
        assertThat(captor.getValue().delaySeconds()).isEqualTo(0);
    }

    @Test
    @DisplayName("receive with empty queue should return null")
    void receiveEmptyShouldReturnNull() {
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(List.of()).build());

        ReceivedMessage<TaskCreatedEvent> result = client.receive("test-queue", TaskCreatedEvent.class);

        assertThat(result).isNull();
    }

    @Test
    @DisplayName("receive with message should deserialize and return")
    void receiveWithMessageShouldDeserialize() throws Exception {
        TaskCreatedEvent event = buildEvent();
        String body = objectMapper.writeValueAsString(event);

        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder()
                        .messages(Message.builder().body(body).receiptHandle("handle-1").build())
                        .build());

        ReceivedMessage<TaskCreatedEvent> result = client.receive("test-queue", TaskCreatedEvent.class);

        assertThat(result).isNotNull();
        assertThat(result.receiptHandle()).isEqualTo("handle-1");
        assertThat(result.payload().getTaskId()).isEqualTo("task-123");
    }

    @Test
    @DisplayName("receive with invalid JSON should delete poison pill and return null")
    void receiveWithInvalidJsonShouldDeletePoisonPill() {
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder()
                        .messages(Message.builder().body("not-json").receiptHandle("bad-handle").build())
                        .build());

        ReceivedMessage<TaskCreatedEvent> result = client.receive("test-queue", TaskCreatedEvent.class);

        assertThat(result).isNull();
        verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    @DisplayName("receiveBatch with empty queue should return empty list")
    void receiveBatchEmptyShouldReturnEmpty() {
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(List.of()).build());

        List<ReceivedMessage<TaskCreatedEvent>> result =
                client.receiveBatch("test-queue", TaskCreatedEvent.class, 5);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("receiveBatch with messages should deserialize all")
    void receiveBatchWithMessagesShouldDeserializeAll() throws Exception {
        TaskCreatedEvent event1 = TaskCreatedEvent.builder().taskId("t1").build();
        TaskCreatedEvent event2 = TaskCreatedEvent.builder().taskId("t2").build();

        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder()
                        .messages(Message.builder()
                                        .body(objectMapper.writeValueAsString(event1))
                                        .receiptHandle("h1").build(),
                                Message.builder()
                                        .body(objectMapper.writeValueAsString(event2))
                                        .receiptHandle("h2").build())
                        .build());

        List<ReceivedMessage<TaskCreatedEvent>> result =
                client.receiveBatch("test-queue", TaskCreatedEvent.class, 10);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).payload().getTaskId()).isEqualTo("t1");
        assertThat(result.get(1).payload().getTaskId()).isEqualTo("t2");
    }

    @Test
    @DisplayName("receiveBatch with maxMessages > 10 should clamp to 10")
    void receiveBatchMaxMessagesClampedTo10() {
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(List.of()).build());

        client.receiveBatch("test-queue", TaskCreatedEvent.class, 100);

        ArgumentCaptor<ReceiveMessageRequest> captor = ArgumentCaptor.forClass(ReceiveMessageRequest.class);
        verify(sqsClient).receiveMessage(captor.capture());
        assertThat(captor.getValue().maxNumberOfMessages()).isEqualTo(10);
    }

    @Test
    @DisplayName("receiveBatch with maxMessages < 1 should clamp to 1")
    void receiveBatchMaxMessagesClampedTo1() {
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(List.of()).build());

        client.receiveBatch("test-queue", TaskCreatedEvent.class, 0);

        ArgumentCaptor<ReceiveMessageRequest> captor = ArgumentCaptor.forClass(ReceiveMessageRequest.class);
        verify(sqsClient).receiveMessage(captor.capture());
        assertThat(captor.getValue().maxNumberOfMessages()).isEqualTo(1);
    }

    @Test
    @DisplayName("receiveBatch with poison pill should skip and delete it")
    void receiveBatchWithPoisonPillShouldDeleteIt() throws Exception {
        TaskCreatedEvent goodEvent = TaskCreatedEvent.builder().taskId("good").build();
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder()
                        .messages(Message.builder()
                                        .body(objectMapper.writeValueAsString(goodEvent))
                                        .receiptHandle("good-handle").build(),
                                Message.builder()
                                        .body("invalid-json")
                                        .receiptHandle("poison-handle").build())
                        .build());

        List<ReceivedMessage<TaskCreatedEvent>> result =
                client.receiveBatch("test-queue", TaskCreatedEvent.class, 5);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).payload().getTaskId()).isEqualTo("good");
        verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    @DisplayName("delete should call SQS deleteMessage")
    void deleteShouldCallSqsDelete() {
        client.delete("test-queue", "receipt-123");

        ArgumentCaptor<DeleteMessageRequest> captor = ArgumentCaptor.forClass(DeleteMessageRequest.class);
        verify(sqsClient).deleteMessage(captor.capture());
        assertThat(captor.getValue().receiptHandle()).isEqualTo("receipt-123");
    }

    @Test
    @DisplayName("queue URL should be cached (single getQueueUrl call)")
    void queueUrlShouldBeCached() {
        client.send("test-queue", "msg1");
        client.send("test-queue", "msg2");

        verify(sqsClient, times(1)).getQueueUrl(any(Consumer.class));
    }

    @Test
    @DisplayName("different queue names should resolve independently")
    void differentQueueNamesShouldResolveIndependently() {
        client.send("queue-a", "msg1");
        client.send("queue-b", "msg2");

        verify(sqsClient, times(2)).getQueueUrl(any(Consumer.class));
    }
}
