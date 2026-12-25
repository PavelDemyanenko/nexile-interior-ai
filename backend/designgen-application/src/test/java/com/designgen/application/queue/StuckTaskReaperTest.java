package com.designgen.application.queue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.application.service.CreditManager;
import com.designgen.application.service.NotificationManager;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.shared.exception.ErrorCodes;

@ExtendWith(MockitoExtension.class)
@DisplayName("StuckTaskReaper")
class StuckTaskReaperTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private CreditManager creditManager;
    @Mock
    private NotificationManager notificationManager;

    @InjectMocks
    private StuckTaskReaper reaper;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(reaper, "stuckTimeoutMinutes", 20);
        ReflectionTestUtils.setField(reaper, "relaxEnabled", true);
    }

    private DesignTask task(String id, TaskStatus status, Integer spent) {
        DesignTask t = new DesignTask();
        t.setTaskId(id);
        t.setUserId("u1");
        t.setStatus(status);
        t.setCreditsSpent(spent);
        t.setUpdatedAt(LocalDateTime.now().minusHours(1));
        return t;
    }

    @Test
    @DisplayName("an old PENDING/PROCESSING task is failed with GENERATION_FAILED and the user is notified")
    void failsStuckTasks() {
        DesignTask pending = task("t1", TaskStatus.PENDING, null);
        DesignTask processing = task("t2", TaskStatus.PROCESSING, 0);
        when(taskRepository.findByStatusAndUpdatedAtBefore(eq(TaskStatus.PENDING), any())).thenReturn(List.of(pending));
        when(taskRepository.findByStatusAndUpdatedAtBefore(eq(TaskStatus.PROCESSING), any())).thenReturn(List.of(processing));

        reaper.reapStuckTasks();

        assertThat(pending.getStatus()).isEqualTo(TaskStatus.FAILED);
        assertThat(pending.getErrorCode()).isEqualTo(ErrorCodes.GENERATION_FAILED);
        assertThat(processing.getStatus()).isEqualTo(TaskStatus.FAILED);
        verify(notificationManager).notifyFailure(eq("t1"), anyString());
        verify(notificationManager).notifyFailure(eq("t2"), anyString());
        verify(creditManager, never()).refundGeneration(anyString(), anyInt(), anyBoolean());
    }

    @Test
    @DisplayName("credits that were already charged are refunded")
    void refundsChargedCredits() {
        DesignTask charged = task("t3", TaskStatus.PROCESSING, 6);
        when(taskRepository.findByStatusAndUpdatedAtBefore(eq(TaskStatus.PENDING), any())).thenReturn(List.of());
        when(taskRepository.findByStatusAndUpdatedAtBefore(eq(TaskStatus.PROCESSING), any())).thenReturn(List.of(charged));

        reaper.reapStuckTasks();

        verify(creditManager).refundGeneration("u1", 6, true);
    }

    @Test
    @DisplayName("RELAX tasks are only reaped when the relax queue is switched off; operator tasks never")
    void relaxOnlyWhenDisabled() {
        when(taskRepository.findByStatusAndUpdatedAtBefore(eq(TaskStatus.PENDING), any())).thenReturn(List.of());
        when(taskRepository.findByStatusAndUpdatedAtBefore(eq(TaskStatus.PROCESSING), any())).thenReturn(List.of());

        reaper.reapStuckTasks();
        verify(taskRepository, never()).findByStatusAndUpdatedAtBefore(eq(TaskStatus.RELAX), any());

        ReflectionTestUtils.setField(reaper, "relaxEnabled", false);
        when(taskRepository.findByStatusAndUpdatedAtBefore(eq(TaskStatus.RELAX), any())).thenReturn(List.of());
        reaper.reapStuckTasks();
        verify(taskRepository).findByStatusAndUpdatedAtBefore(eq(TaskStatus.RELAX), any());
        verify(taskRepository, never()).findByStatusAndUpdatedAtBefore(eq(TaskStatus.AWAITING_OPERATOR), any());
    }
}
