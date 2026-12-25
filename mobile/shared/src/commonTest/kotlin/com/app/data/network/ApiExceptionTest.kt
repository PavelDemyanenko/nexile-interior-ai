package com.app.data.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApiExceptionTest {

    @Test
    fun isForbiddenAndIsRateLimitedMatchTheirHttpStatus() {
        val forbidden = ApiException("Access denied", code = "SEC_5002", httpStatus = 403)
        val rateLimited = ApiException("Rate limit exceeded", code = "SEC_5004", httpStatus = 429)

        assertTrue(forbidden.isForbidden)
        assertFalse(forbidden.isRateLimited)
        assertTrue(rateLimited.isRateLimited)
        assertFalse(rateLimited.isForbidden)
    }

    @Test
    fun guestOrUnregisteredForbiddenGetsARussianAccountMessage_notTheRawServerText() {
        val guestDenied = ApiException("Access denied", code = "SEC_5002", httpStatus = 403)
        val accountRequired = ApiException("Account required", code = "USER_1006", httpStatus = 403)

        assertEquals(
            "Это действие доступно только зарегистрированным пользователям. Войдите или создайте аккаунт.",
            guestDenied.uiMessage(),
        )
        assertEquals(guestDenied.uiMessage(), accountRequired.uiMessage())
    }

    @Test
    fun freeGenerationLimitGetsItsOwnMessage_evenThoughHttpStatusIs429() {
        val limitReached = ApiException(
            "Daily free-generation cap reached", code = "PROC_3012", httpStatus = 429,
        )

        assertEquals(
            "Бесплатные генерации на сегодня закончились. Попробуйте завтра или используйте платную генерацию.",
            limitReached.uiMessage(),
        )
    }

    @Test
    fun freeManualGenerationAlreadyUsedIsShownInRussian_notAsTheRawEnglishServerText() {
        val alreadyUsed = ApiException("Free manual generation already used", code = "PROC_3010", httpStatus = 409)

        assertEquals(
            "Бесплатная генерация уже использована. Воспользуйтесь быстрой или платной генерацией.",
            alreadyUsed.uiMessage(),
        )
    }

    @Test
    fun genericRateLimitGetsAWaitMessage_distinctFromTheFreeGenerationCap() {
        val rateLimited = ApiException("Rate limit exceeded. Please try again later.", code = "SEC_5004", httpStatus = 429)

        assertEquals("Слишком много запросов. Подождите немного и попробуйте снова.", rateLimited.uiMessage())
    }

    @Test
    fun unknownForbiddenOrRateLimitStatusStillGetsAGenericRussianMessage_asAFallback() {
        val forbiddenUnknownCode = ApiException("some backend text", code = "SOME_OTHER_CODE", httpStatus = 403)
        val rateLimitedUnknownCode = ApiException("some backend text", code = "SOME_OTHER_CODE", httpStatus = 429)

        assertEquals("Действие недоступно для вашей учётной записи.", forbiddenUnknownCode.uiMessage())
        assertEquals("Слишком много запросов. Подождите немного и попробуйте снова.", rateLimitedUnknownCode.uiMessage())
    }

    @Test
    fun everythingElseStillFallsBackToTheServersOwnMessage() {
        val notFound = ApiException("Preset not found", code = "PRESET_1001", httpStatus = 404)
        val connectivity = ApiException("unused", code = "0", httpStatus = 0, isConnectivity = true)

        assertEquals("Preset not found", notFound.uiMessage())
        assertEquals("Нет соединения с сервером", connectivity.uiMessage())
    }
}
