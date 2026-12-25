package com.designgen.api.dto.response;

import com.designgen.application.tools.ImageGenerationTool;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Raw generation-cost constants, so clients can preview a price without hardcoding a copy of
 * them (see {@link ImageGenerationTool#getPricingConfig()}). Display-only - the backend always
 * recomputes the real charge at generation time, this response never affects billing itself.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PricingResponse {

    private int cost1k;
    private int cost2k;
    private int cost4k;
    private double premiumMultiplier;
    private int manualSurcharge;

    public static PricingResponse from(ImageGenerationTool.PricingConfig config) {
        return PricingResponse.builder()
                .cost1k(config.cost1k())
                .cost2k(config.cost2k())
                .cost4k(config.cost4k())
                .premiumMultiplier(config.premiumMultiplier())
                .manualSurcharge(config.manualSurcharge())
                .build();
    }
}
