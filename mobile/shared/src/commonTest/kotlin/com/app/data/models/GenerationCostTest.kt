package com.app.data.models

import kotlin.test.Test
import kotlin.test.assertEquals

class GenerationCostTest {

    @Test
    fun fastIsBaseTimesTwoWithoutSurcharge() {
        assertEquals(6, computeGenerationCost(Resolution.RES_1K, GenerationMode.FAST))
        assertEquals(8, computeGenerationCost(Resolution.RES_2K, GenerationMode.FAST))
        assertEquals(10, computeGenerationCost(Resolution.RES_4K, GenerationMode.FAST))
    }

    @Test
    fun manualEconomIsBasePlusSurcharge() {
        assertEquals(4, computeGenerationCost(Resolution.RES_1K, GenerationMode.RELAX))
        assertEquals(5, computeGenerationCost(Resolution.RES_2K, GenerationMode.RELAX))
        assertEquals(6, computeGenerationCost(Resolution.RES_4K, GenerationMode.RELAX))
    }

    @Test
    fun premiumMultipliesAfterSurchargeAndRoundsUp() {
        assertEquals(6, computeGenerationCost(Resolution.RES_1K, GenerationMode.RELAX, premium = true))
        assertEquals(9, computeGenerationCost(Resolution.RES_4K, GenerationMode.RELAX, premium = true))
        assertEquals(9, computeGenerationCost(Resolution.RES_1K, GenerationMode.FAST, premium = true))
    }

    @Test
    fun serverSurchargeOverridesTheFallback() {
        val pricing = GenerationPricing.from(PricingResponse(cost1k = 3, cost2k = 4, cost4k = 5, manualSurcharge = 2))
        assertEquals(5, computeGenerationCost(Resolution.RES_1K, GenerationMode.RELAX, pricing = pricing))
    }
}
