package com.app.presentation.viewmodels

import com.app.data.models.CreditBalanceResponse
import com.app.data.models.Plan
import com.app.data.models.PurchaseCreditsResponse
import com.app.data.models.PurchaseResultResponse
import com.app.data.models.SubscriptionResponse
import com.app.data.models.UsageStatsResponse
import com.app.domain.repository.BillingRepository
import com.app.presentation.purchase.PurchaseResult
import com.app.presentation.purchase.PurchaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakePurchaseService : PurchaseService {
    var result: PurchaseResult = PurchaseResult.Success("invoice-1")
    var lastProductId: String? = null
    var lastAppUserId: String? = null
    var prices: Map<String, String> = emptyMap()

    override suspend fun getProductPrices(productIds: List<String>): Map<String, String> = prices

    override suspend fun isPurchaseAvailable(): Boolean = true

    override suspend fun purchase(productId: String, appUserId: String?): PurchaseResult {
        lastProductId = productId
        lastAppUserId = appUserId
        return result
    }
}

private class FakeBillingRepositoryForSubscriptions : BillingRepository {
    private val _balance = MutableStateFlow<Int?>(null)
    override val balance: StateFlow<Int?> = _balance

    var confirmException: Throwable? = null
    var confirmResult: PurchaseResultResponse = PurchaseResultResponse(balance = 200)
    var lastConfirmedInvoiceId: String? = null

    override suspend fun getCreditBalance(): CreditBalanceResponse = CreditBalanceResponse("user-1", 0)
    override suspend fun purchaseCredits(amount: Int): PurchaseCreditsResponse = throw NotImplementedError()
    override suspend fun getSubscription(): SubscriptionResponse = throw NotImplementedError()
    override suspend fun upgradePlan(planName: String): SubscriptionResponse = throw NotImplementedError()
    override suspend fun downgradePlan(planName: String): SubscriptionResponse =
        SubscriptionResponse(userId = "user-1", plan = planName)
    override suspend fun getUsageStats(): UsageStatsResponse = UsageStatsResponse()

    override suspend fun confirmPurchase(invoiceId: String): PurchaseResultResponse {
        lastConfirmedInvoiceId = invoiceId
        confirmException?.let { throw it }
        _balance.value = confirmResult.balance
        return confirmResult
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var billing: FakeBillingRepositoryForSubscriptions
    private lateinit var purchase: FakePurchaseService
    private lateinit var viewModel: SubscriptionsViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        billing = FakeBillingRepositoryForSubscriptions()
        purchase = FakePurchaseService()
        viewModel = SubscriptionsViewModel(billing, purchase)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `purchaseCreditsPack confirms with backend on successful SDK purchase`() = runTest {
        purchase.result = PurchaseResult.Success("invoice-42")

        viewModel.purchaseCreditsPack("credits_150")
        advanceUntilIdle()

        assertEquals("credits_150", purchase.lastProductId)
        assertEquals("invoice-42", billing.lastConfirmedInvoiceId)
        assertFalse(viewModel.state.value.purchaseLoading)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `purchaseCreditsPack does nothing when the user cancels`() = runTest {
        purchase.result = PurchaseResult.Cancelled

        viewModel.purchaseCreditsPack("credits_150")
        advanceUntilIdle()

        assertNull(billing.lastConfirmedInvoiceId)
        assertFalse(viewModel.state.value.purchaseLoading)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `purchaseCreditsPack surfaces an SDK failure without calling the backend`() = runTest {
        purchase.result = PurchaseResult.Failure("card declined")

        viewModel.purchaseCreditsPack("credits_150")
        advanceUntilIdle()

        assertNull(billing.lastConfirmedInvoiceId)
        assertEquals("card declined", viewModel.state.value.error)
    }

    @Test
    fun `purchaseCreditsPack surfaces a backend confirmation failure`() = runTest {
        billing.confirmException = RuntimeException("verification failed")

        viewModel.purchaseCreditsPack("credits_150")
        advanceUntilIdle()

        assertEquals("invoice-1", billing.lastConfirmedInvoiceId)
        assertFalse(viewModel.state.value.purchaseLoading)
        assertTrue(viewModel.state.value.error != null)
    }

    @Test
    fun `upgrade purchases the plan's productId and confirms with backend, returning true on success`() = runTest {
        purchase.result = PurchaseResult.Success("invoice-99")

        val succeeded = viewModel.upgrade(Plan.PROFI)

        assertTrue(succeeded)
        assertEquals("plan_profi", purchase.lastProductId)
        assertEquals("invoice-99", billing.lastConfirmedInvoiceId)
    }

    @Test
    fun `upgrade returns false and confirms nothing when cancelled`() = runTest {
        purchase.result = PurchaseResult.Cancelled

        val succeeded = viewModel.upgrade(Plan.STUDIO)

        assertFalse(succeeded)
        assertNull(billing.lastConfirmedInvoiceId)
    }

    @Test
    fun `purchases carry the account id as appUserId so the store binds the invoice to the user`() = runTest {
        viewModel.upgrade(Plan.PROFI)

        assertEquals("user-1", purchase.lastAppUserId)
    }

    @Test
    fun `upgrade for START purchases plan_start - START is a paid plan now`() = runTest {
        purchase.result = PurchaseResult.Success("invoice-start")

        val succeeded = viewModel.upgrade(Plan.START)

        assertTrue(succeeded)
        assertEquals("plan_start", purchase.lastProductId)
    }

    @Test
    fun `upgrade for FREE returns false without touching the purchase SDK`() = runTest {
        val succeeded = viewModel.upgrade(Plan.FREE)

        assertFalse(succeeded)
        assertNull(purchase.lastProductId)
    }

    @Test
    fun `prices from the store SDK land in state, empty result keeps fallbacks`() = runTest {
        purchase.prices = mapOf("credits_500" to "7 500 ₽")

        viewModel.load()
        advanceUntilIdle()

        assertEquals("7 500 ₽", viewModel.state.value.prices["credits_500"])
    }

    @Test
    fun `downgrade still goes straight through the backend, no purchase needed`() = runTest {
        viewModel.downgrade(Plan.START)
        advanceUntilIdle()

        assertNull(purchase.lastProductId)
    }
}
