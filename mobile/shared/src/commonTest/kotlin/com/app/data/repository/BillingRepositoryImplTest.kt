package com.app.data.repository

import com.app.data.models.CreditBalanceResponse
import com.app.data.models.PurchaseCreditsRequest
import com.app.data.models.PurchaseCreditsResponse
import com.app.data.network.ApiService
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BillingRepositoryImplTest {

    @Test
    fun `getCreditBalance updates StateFlow`() = runTest {
        val api = FakeBillingApi(balance = 42)
        val repo = BillingRepositoryImpl(api)

        assertNull(repo.balance.value)

        val result = repo.getCreditBalance()

        assertEquals(42, result.balance)
        assertEquals(42, repo.balance.value)
    }

    @Test
    fun `purchaseCredits updates StateFlow with new balance`() = runTest {
        val api = FakeBillingApi(balance = 10, purchaseBalance = 110)
        val repo = BillingRepositoryImpl(api)

        repo.getCreditBalance()
        assertEquals(10, repo.balance.value)

        repo.purchaseCredits(100)

        assertEquals(110, repo.balance.value)
    }

    @Test
    fun `balance is null before first fetch`() = runTest {
        val api = FakeBillingApi(balance = 5)
        val repo = BillingRepositoryImpl(api)

        assertNull(repo.balance.value)
    }
}

private class FakeBillingApi(
    private val balance: Int,
    private val purchaseBalance: Int = balance,
) : ApiService by NoOpApi() {

    override suspend fun getCreditBalance() = CreditBalanceResponse(userId = "user-1", balance = balance)

    override suspend fun purchaseCredits(req: PurchaseCreditsRequest): PurchaseCreditsResponse {
        return PurchaseCreditsResponse(userId = "user-1", purchased = req.amount, balance = purchaseBalance)
    }
}
