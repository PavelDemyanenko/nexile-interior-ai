package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.application.graph.DesignState;
import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.infrastructure.queue.producer.TaskProducer;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
@DisplayName("DesignGeneratorService.getTaskStatus products durability tests")
class DesignGeneratorServiceProductsFallbackTest {

    @Mock
    private TaskProcessor taskProcessor;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskProducer taskProducer;
    @Mock
    private NotificationManager notificationManager;
    @Mock
    private RedisProgressNotifier redisProgressNotifier;
    @Mock
    private CreditService creditService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private DesignGeneratorService designGeneratorService;

    @BeforeEach
    void setUp() {
        designGeneratorService = new DesignGeneratorService(
                taskProcessor, taskRepository, taskProducer, notificationManager,
                redisProgressNotifier, objectMapper, creditService);
    }

    @Test
    @DisplayName("falls back to the task's persisted products once the Redis cache is empty")
    void fallsBackToDbWhenRedisCacheExpired() throws Exception {
        DesignTask task = DesignTask.builder()
                .taskId("task-1")
                .userId("user-1")
                .imagePath("/img.jpg")
                .status(TaskStatus.COMPLETED)
                .productsJson(objectMapper.writeValueAsString(
                        List.of(java.util.Map.of("productId", "sofa-1", "name", "Sofa"))))
                .build();

        when(taskRepository.findByTaskId("task-1")).thenReturn(Optional.of(task));
        when(redisProgressNotifier.getCachedStatus("task-1")).thenReturn(null);
        when(redisProgressNotifier.getProducts("task-1")).thenReturn(List.of());

        DesignState state = designGeneratorService.getTaskStatus("task-1");

        assertThat(state.getProducts()).hasSize(1);
        assertThat(state.getProducts().get(0).toString()).contains("sofa-1");
    }

    @Test
    @DisplayName("prefers the fresh Redis cache over the persisted snapshot when both are present")
    void prefersRedisCacheWhenPresent() {
        DesignTask task = DesignTask.builder()
                .taskId("task-1")
                .userId("user-1")
                .imagePath("/img.jpg")
                .status(TaskStatus.COMPLETED)
                .productsJson("[{\"productId\":\"stale-sofa\"}]")
                .build();

        when(taskRepository.findByTaskId("task-1")).thenReturn(Optional.of(task));
        when(redisProgressNotifier.getCachedStatus("task-1")).thenReturn(null);
        when(redisProgressNotifier.getProducts("task-1"))
                .thenReturn(List.of(java.util.Map.of("productId", "fresh-sofa")));

        DesignState state = designGeneratorService.getTaskStatus("task-1");

        assertThat(state.getProducts()).hasSize(1);
        assertThat(state.getProducts().get(0).toString()).contains("fresh-sofa");
    }
}
