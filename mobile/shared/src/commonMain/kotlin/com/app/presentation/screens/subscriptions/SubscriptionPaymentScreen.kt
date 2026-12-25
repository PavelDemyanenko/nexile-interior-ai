package com.app.presentation.screens.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.data.models.GenerationMode
import com.app.data.models.Plan
import com.app.data.models.Resolution
import com.app.data.models.computeGenerationCost
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.theme.AppColors
import com.app.presentation.viewmodels.SubscriptionsViewModel
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SubscriptionPaymentScreen(
    plan: String,
    onPay: () -> Unit,
    onBack: () -> Unit,
    onCreditsClick: () -> Unit = {},
) {
    val planEnum = Plan.fromName(plan) ?: Plan.START
    val viewModel: SubscriptionsViewModel = koinViewModel()
    val state by viewModel.state.collectAsState()
    val priceLabel = planPriceLabel(planEnum.name, state.prices)
    val credits by viewModel.credits.collectAsState()
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "Оплата тарифа", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)

        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Тариф: ${planEnum.name}", color = AppColors.OnSurface, fontWeight = FontWeight.Bold)
            Text("$priceLabel / месяц", color = AppColors.AccentPrimary, fontWeight = FontWeight.SemiBold)

            Spacer(Modifier.padding(4.dp))

            Text("Включено в тариф:", color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
            PlanRow(label = "AI-кредитов в месяц", value = "${planEnum.creditsPerMonth}")
            val fastGenerations1k =
                planEnum.creditsPerMonth / computeGenerationCost(Resolution.RES_1K, GenerationMode.FAST)
            PlanRow(label = "Быстрых генераций 1K (≈)", value = "$fastGenerations1k")
            PlanRow(label = "Максимальное разрешение", value = planEnum.maxResolution)
            Text("1 дизайн = от 4 до 10 кредитов", color = AppColors.TextSecondary, fontSize = 12.sp)
            Text(
                "Подписка продлевается ежемесячно через магазин приложений, отменить её можно в магазине приложений. Неиспользованные кредиты подписки сгорают в конце периода; кредиты из пакетов не сгорают.",
                color = AppColors.TextSecondary, fontSize = 12.sp,
            )

            Spacer(Modifier.padding(8.dp))

            Text("Способ оплаты:", color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
            Text("Оплата в магазине", color = AppColors.TextSecondary)

            state.error?.let {
                Text(it, color = AppColors.StatusError, fontSize = 13.sp)
            }

            Spacer(Modifier.padding(8.dp))

            PrimaryButton(
                text = if (state.purchaseLoading) "Оплата..." else "Оплатить $priceLabel",
                enabled = !state.purchaseLoading,
                onClick = {
                    scope.launch {
                        if (viewModel.upgrade(planEnum)) {
                            onPay()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PlanRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = AppColors.TextSecondary)
        Text(value, color = AppColors.OnSurface, fontWeight = FontWeight.Medium)
    }
}
