package com.app.presentation.screens.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.theme.AppColors
import com.app.presentation.viewmodels.SubscriptionsViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SubscriptionActiveScreen(onContinue: () -> Unit, onCreditsClick: () -> Unit = {}) {
    val viewModel: SubscriptionsViewModel = koinViewModel()
    val credits by viewModel.credits.collectAsState()

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "Подписка активирована", onBack = onContinue, credits = credits ?: 0, onCreditsClick = onCreditsClick)
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(AppColors.StatusSuccess, AppColors.AccentPrimary))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = "Готово", tint = Color.White)
            }
            Spacer(Modifier.padding(16.dp))
            Text("Подписка успешно активирована!", color = AppColors.OnSurface, fontWeight = FontWeight.Bold)
            Spacer(Modifier.padding(8.dp))
            Text(
                "Кредиты начислены на ваш баланс. Приятного использования!",
                color = AppColors.TextSecondary,
            )
            Spacer(Modifier.padding(24.dp))
            PrimaryButton(
                text = "Продолжить",
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
