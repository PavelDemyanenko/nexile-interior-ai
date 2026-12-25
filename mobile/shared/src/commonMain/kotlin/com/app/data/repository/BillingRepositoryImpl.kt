package com.app.data.repository

import com.app.data.models.PurchaseCreditsRequest
import com.app.data.models.UpgradePlanRequest
import com.app.data.network.ApiService
import com.app.domain.repository.BillingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class BillingRepositoryImpl(private val api: ApiService) : BillingRepository {

    private val _balance = MutableStateFlow<Int?>(null)
    override val balance = _balance.asStateFlow()

    override suspend fun getCreditBalance(): com.app.data.models.CreditBalanceResponse {
        val resp = api.getCreditBalance()
        _balance.value = resp.balance
        return resp
    }

    override suspend fun purchaseCredits(amount: Int): com.app.data.models.PurchaseCreditsResponse {
        val resp = api.purchaseCredits(PurchaseCreditsRequest(amount))
        _balance.value = resp.balance
        return resp
    }

    override suspend fun getSubscription() = api.getSubscription()

    override suspend fun upgradePlan(planName: String) = api.upgradePlan(UpgradePlanRequest(planName))

    override suspend fun downgradePlan(planName: String) = api.downgradePlan(UpgradePlanRequest(planName))

    override suspend fun getUsageStats() = api.getUsageStats()

    override suspend fun confirmPurchase(invoiceId: String): com.app.data.models.PurchaseResultResponse {
        val resp = api.confirmPurchase(invoiceId)
        _balance.value = resp.balance
        return resp
    }
}
