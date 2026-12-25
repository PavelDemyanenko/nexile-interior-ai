package com.designgen.api.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.api.dto.request.DesignRequest;
import com.designgen.application.service.DesignGeneratorService;
import com.designgen.application.service.IdempotencyService;
import com.designgen.application.service.PresetService;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.model.GenerationMode;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.designgen.shared.security.CurrentUserProvider;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
@DisplayName("DesignController: Relax mode when the relax queue is off")
class DesignControllerRelaxTest {

    @Mock
    private DesignGeneratorService designService;
    @Mock
    private CurrentUserProvider currentUserProvider;
    @Mock
    private IdempotencyService idempotencyService;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private PresetService presetService;
    @Mock
    private ImageGenerationTool imageGenerationTool;

    @InjectMocks
    private DesignController controller;

    @Test
    @DisplayName("mode=Relax is rejected with VALID_2001 and nothing is created")
    void relaxRejectedWhenDisabled() {
        ReflectionTestUtils.setField(controller, "relaxEnabled", false);
        DesignRequest request = new DesignRequest();
        request.setImagePath("/x.jpg");
        request.setMode(GenerationMode.RELAX);

        assertThatThrownBy(() -> controller.generateDesign(request, null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ErrorCodes.INVALID_INPUT);
        verify(designService, never()).generateDesign(any(), any(), any(), any(), any(), any());
    }
}
