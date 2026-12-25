package com.app.presentation.screens.checkout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.presentation.components.FilterChip
import com.app.presentation.components.GlassTextInput
import com.app.presentation.components.LoadingIndicator
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.theme.AppColors
import com.app.presentation.viewmodels.CheckoutViewModel
import com.app.presentation.viewmodels.PaymentMethod
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CheckoutScreen(orderId: String, onPay: () -> Unit, onBack: () -> Unit, onCreditsClick: () -> Unit = {}) {
    val viewModel: CheckoutViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    LaunchedEffect(orderId) { viewModel.setOrderId(orderId) }

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "Оформление заказа", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassTextInput(
                label = "Адрес доставки",
                value = state.shippingAddress,
                onValueChange = { viewModel.onAddressChange(it) },
                placeholder = "г. Москва, ул. ...",
            )
            Text("Способ оплаты", color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        label = when (method) {
                            PaymentMethod.CARD -> "Банковская карта"
                            PaymentMethod.APPLE_PAY -> "Apple Pay"
                            PaymentMethod.CRYPTO -> "Crypto"
                        },
                        selected = state.paymentMethod == method,
                        onClick = { viewModel.onPaymentMethod(method) },
                    )
                }
            }
            state.error?.let {
                Text(it, color = AppColors.StatusError)
            }
            Spacer(Modifier.height(16.dp))
            if (state.loading) LoadingIndicator()
            else PrimaryButton(text = "Подтвердить и оплатить", onClick = {
                viewModel.confirmAndPay()
                onPay()
            }, fullMax = true)
        }
    }
}

@Composable
fun PaymentProcessingScreen(onDone: () -> Unit) {
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(2000); onDone() }
    androidx.compose.foundation.layout.Box(
        modifier = Modifier.fillMaxSize().background(AppColors.Background),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            LoadingIndicator()
            Spacer(Modifier.height(16.dp))
            Text("Обработка платежа...", color = AppColors.OnSurface)
        }
    }
}

@Composable
fun OrderConfirmedScreen(
    orderId: String,
    onCreateAnother: () -> Unit,
    onViewOrder: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().background(AppColors.Background).padding(24.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("✅", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        Text("Заказ подтверждён!", color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
        Text("Спасибо за покупку", color = AppColors.TextSecondary)
        Spacer(Modifier.height(32.dp))
        PrimaryButton(text = "Создать другой дизайн", onClick = onCreateAnother, fullMax = true)
        Spacer(Modifier.height(12.dp))
        com.app.presentation.components.SecondaryButton(text = "Посмотреть заказ", onClick = onViewOrder, fullMax = true)
    }
}