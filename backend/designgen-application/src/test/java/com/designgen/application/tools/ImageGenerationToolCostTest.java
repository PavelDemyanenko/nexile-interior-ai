package com.designgen.application.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.application.ai.AiGateway;
import com.designgen.application.queue.BatchAggregator;
import com.designgen.application.service.NotificationManager;
import com.designgen.application.service.PresetService;
import com.designgen.application.service.ProductMatchingService;
import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.infrastructure.storage.StorageService;

@DisplayName("ImageGenerationTool credit costs (base 3/4/5, manual surcharge 1, premium x1.5)")
class ImageGenerationToolCostTest {

    private PresetService presetService;
    private ImageGenerationTool tool;

    @BeforeEach
    void setUp() {
        presetService = mock(PresetService.class);
        tool = new ImageGenerationTool(
                mock(AiGateway.class), mock(StorageService.class), mock(CreditService.class),
                mock(BatchAggregator.class), mock(ProductMatchingService.class), presetService,
                mock(NotificationManager.class), "1K", "Fast", 3, 4, 5, 1.5, 1, "model", 0.9f);
        when(presetService.isPremium("premium")).thenReturn(true);
    }

    @Test
    @DisplayName("FAST is base x2 with no manual surcharge: 6/8/10")
    void fastCosts() {
        assertThat(tool.calculateExpectedCost(Resolution.RES_1K, GenerationMode.FAST, null)).isEqualTo(6);
        assertThat(tool.calculateExpectedCost(Resolution.RES_2K, GenerationMode.FAST, null)).isEqualTo(8);
        assertThat(tool.calculateExpectedCost(Resolution.RES_4K, GenerationMode.FAST, null)).isEqualTo(10);
    }

    @Test
    @DisplayName("paid manual (Эконом) is base + surcharge: 4/5/6")
    void manualCosts() {
        assertThat(tool.calculateManualGenerationCost(Resolution.RES_1K, false)).isEqualTo(4);
        assertThat(tool.calculateManualGenerationCost(Resolution.RES_2K, false)).isEqualTo(5);
        assertThat(tool.calculateManualGenerationCost(Resolution.RES_4K, false)).isEqualTo(6);
    }

    @Test
    @DisplayName("premium multiplier applies after the surcharge and rounds up")
    void premiumCosts() {
        assertThat(tool.calculateManualGenerationCost(Resolution.RES_1K, true)).isEqualTo(6);   // ceil(4*1.5)
        assertThat(tool.calculateManualGenerationCost(Resolution.RES_4K, true)).isEqualTo(9);   // ceil(6*1.5)
        assertThat(tool.calculateExpectedCost(Resolution.RES_1K, GenerationMode.FAST, "premium")).isEqualTo(9); // ceil(6*1.5)
    }

    @Test
    @DisplayName("pricing config exposes the surcharge for clients")
    void pricingConfig() {
        assertThat(tool.getPricingConfig())
                .isEqualTo(new ImageGenerationTool.PricingConfig(3, 4, 5, 1.5, 1));
    }
}
