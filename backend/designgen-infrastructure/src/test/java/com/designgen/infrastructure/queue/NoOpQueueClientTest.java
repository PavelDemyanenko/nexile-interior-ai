package com.designgen.infrastructure.queue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("NoOpQueueClient unit tests")
class NoOpQueueClientTest {

    private final NoOpQueueClient client = new NoOpQueueClient();

    @Test
    @DisplayName("send should not throw")
    void sendShouldNotThrow() {
        client.send("test-queue", "message");
    }

    @Test
    @DisplayName("sendWithDelay should not throw")
    void sendWithDelayShouldNotThrow() {
        client.sendWithDelay("test-queue", "message", 5);
    }

    @Test
    @DisplayName("receive should return null")
    void receiveShouldReturnNull() {
        assertThat(client.receive("test-queue", TaskCreatedEvent.class)).isNull();
    }

    @Test
    @DisplayName("receiveBatch should return empty list")
    void receiveBatchShouldReturnEmptyList() {
        assertThat(client.receiveBatch("test-queue", TaskCreatedEvent.class, 10))
                .isEmpty();
    }

    @Test
    @DisplayName("delete should not throw")
    void deleteShouldNotThrow() {
        client.delete("test-queue", "receipt-handle");
    }

    @Test
    @DisplayName("receiveBatch with different type should still return empty")
    void receiveBatchWithDifferentType() {
        assertThat(client.receiveBatch("queue", String.class, 5)).isEmpty();
    }

    @Test
    @DisplayName("send null message should not throw")
    void sendNullMessageShouldNotThrow() {
        client.send("queue", null);
    }

    @Test
    @DisplayName("multiple sends should not throw")
    void multipleSendsShouldNotThrow() {
        for (int i = 0; i < 100; i++) {
            client.send("queue", "msg-" + i);
        }
    }

    @Test
    @DisplayName("receiveBatch with max 0 should return empty")
    void receiveBatchWithMaxZero() {
        List<QueueClient.ReceivedMessage<String>> result =
                client.receiveBatch("queue", String.class, 0);
        assertThat(result).isEmpty();
    }
}
