package com.app.data.network

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemorySecureStorage : SecureStorage {
    val map = mutableMapOf<String, String?>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String?) { map[key] = value }
    override fun clear() = map.clear()
}

@OptIn(ExperimentalCoroutinesApi::class)
class TokenStorageTest {

    @Test
    fun `saveAuth with roles keeps the guest flag, without roles it is lost`() {
        val storage = TokenStorage(InMemorySecureStorage())

        storage.saveAuth("a", "r", "guest-1", listOf("GUEST"))
        assertTrue(storage.isGuest)

        // Регрессия: refresh раньше вызывал saveAuth без ролей и стирал GUEST.
        storage.saveAuth("a2", "r2", "guest-1")
        assertFalse(storage.isGuest)
    }

    @Test
    fun `expireSession clears the session and tells the UI to show login`() = runTest(UnconfinedTestDispatcher()) {
        val storage = TokenStorage(InMemorySecureStorage())
        storage.saveAuth("a", "r", "u1", listOf("USER"))

        var notified = false
        val job = launch { storage.sessionExpired.first(); notified = true }
        storage.expireSession()
        job.join()

        assertTrue(notified)
        assertNull(storage.accessToken.value)
        assertNull(storage.refreshToken.value)
        assertEquals(false, storage.isAuthorized)
    }

    @Test
    fun `installId is stable, created once and survives logout`() {
        val storage = TokenStorage(InMemorySecureStorage())

        val first = storage.installId
        assertEquals(32, first.length)
        assertEquals(first, storage.installId)

        storage.saveAuth("a", "r", "u1", listOf("USER"))
        storage.clear()

        // A new account on the same phone must not look like a new device.
        assertEquals(first, storage.installId)
    }
}
