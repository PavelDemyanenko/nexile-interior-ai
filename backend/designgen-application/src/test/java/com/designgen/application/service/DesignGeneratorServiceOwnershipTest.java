package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.billing.service.CreditService;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.infrastructure.queue.producer.TaskProducer;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
@DisplayName("DesignGeneratorService.verifyTaskOwnership unit tests")
class DesignGeneratorServiceOwnershipTest {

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
    private ObjectMapper objectMapper;
    @Mock
    private CreditService creditService;

    @InjectMocks
    private DesignGeneratorService designGeneratorService;

    @Test
    @DisplayName("passes silently when the caller owns the task")
    void allowsOwner() {
        when(taskRepository.findUserIdByTaskId("task-1")).thenReturn(Optional.of("user-1"));

        assertThatCode(() -> designGeneratorService.verifyTaskOwnership("task-1", "user-1"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("rejects a caller who does not own the task")
    void rejectsNonOwner() {
        when(taskRepository.findUserIdByTaskId("task-1")).thenReturn(Optional.of("user-1"));

        assertThatThrownBy(() -> designGeneratorService.verifyTaskOwnership("task-1", "user-2"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(ErrorCodes.AUTHORIZATION_FAILED);
    }

    @Test
    @DisplayName("rejects with TASK_NOT_FOUND when the task does not exist")
    void rejectsMissingTask() {
        when(taskRepository.findUserIdByTaskId("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> designGeneratorService.verifyTaskOwnership("missing", "user-1"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(ErrorCodes.TASK_NOT_FOUND);
    }
}
