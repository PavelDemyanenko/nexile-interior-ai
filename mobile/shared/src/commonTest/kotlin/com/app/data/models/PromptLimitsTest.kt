package com.app.data.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PromptLimitsTest {

    @Test
    fun freeTextIsTruncatedToLimit() {
        val result = limitCustomPrompt("a".repeat(CUSTOM_PROMPT_MAX_LENGTH + 50))
        assertEquals(CUSTOM_PROMPT_MAX_LENGTH, result.length)
    }

    @Test
    fun freeTextWithinLimitIsUntouched() {
        assertEquals("добавить кота на диван", limitCustomPrompt("добавить кота на диван"))
    }

    @Test
    fun compiledPromptIsTrimmedAndTruncatedToServerLimit() {
        val result = limitCompiledPrompt("  " + "b".repeat(COMPILED_PROMPT_MAX_LENGTH + 10) + "  ")
        assertEquals(COMPILED_PROMPT_MAX_LENGTH, result?.length)
    }

    @Test
    fun blankCompiledPromptBecomesNull() {
        assertNull(limitCompiledPrompt("   "))
        assertNull(limitCompiledPrompt(null))
    }

    @Test
    fun worstCaseCompiledPromptFitsServerLimit() {
        // ~200 chars of toggles/sliders + a full-length free-text field must not be cut off.
        val overhead = "Keep existing flooring. Keep existing wall color. Dominant color: Emerald Green. " +
            "Vegetation density: 100%. Lighting intensity: 100%. "
        val compiled = overhead + "x".repeat(CUSTOM_PROMPT_MAX_LENGTH)
        assertEquals(compiled, limitCompiledPrompt(compiled))
    }
}
