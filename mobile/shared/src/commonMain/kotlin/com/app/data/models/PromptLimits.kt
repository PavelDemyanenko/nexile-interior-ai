package com.app.data.models

/** Максимум символов свободного текста «Специальные инструкции» на экране уточнения настроек. */
const val CUSTOM_PROMPT_MAX_LENGTH = 500

/**
 * Максимум символов итогового `customPrompt`, который реально уходит на сервер (свободный текст
 * + скомпилированные тумблеры/слайдеры, ~200 символов). Зеркало серверного лимита
 * `PromptLimits.CUSTOM_PROMPT_MAX_LENGTH` (backend, `@Size` на `DesignRequest`/`ManualGenerationRequest`) -
 * значения должны меняться вместе.
 */
const val COMPILED_PROMPT_MAX_LENGTH = 1000

fun limitCustomPrompt(text: String): String = text.take(CUSTOM_PROMPT_MAX_LENGTH)

fun limitCompiledPrompt(prompt: String?): String? =
    prompt?.trim()?.take(COMPILED_PROMPT_MAX_LENGTH)?.takeIf { it.isNotEmpty() }
