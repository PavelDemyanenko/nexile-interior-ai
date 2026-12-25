package com.app.presentation.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.data.models.OrderResponse
import com.app.data.models.OrderStatus
import com.app.presentation.components.EmptyState
import com.app.presentation.components.ErrorState
import com.app.presentation.components.ListState
import com.app.presentation.components.formatPrice
import com.app.presentation.components.LoadingIndicator
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.theme.AppColors
import com.app.presentation.viewmodels.OrderHistoryViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Экран истории заказов: список заказов пользователя с статусами.
 */
@Composable
fun OrderHistoryScreen(onBack: () -> Unit, onCreditsClick: () -> Unit = {}) {
    val viewModel: OrderHistoryViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "История заказов", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)

        when (val s = state) {
            is ListState.Loading -> LoadingIndicator(modifier = Modifier.padding(32.dp))
            is ListState.Empty -> EmptyState(
                icon = Icons.Filled.ShoppingBag,
                title = "Заказов пока нет",
                description = "Сгенерируйте дизайн и оформите заказ",
                modifier = Modifier.fillMaxSize(),
            )
            is ListState.Error -> ErrorState(
                message = s.message,
                onRetry = { viewModel.load() },
                modifier = Modifier.fillMaxSize(),
            )
            is ListState.Loaded -> LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(s.items, key = { it.orderId }) { order ->
                    OrderCard(order)
                }
            }
        }
    }
}

@Composable
private fun OrderCard(order: OrderResponse) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "Заказ #${order.orderId.take(8)}",
                color = AppColors.OnSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = order.status ?: "—",
                color = when (OrderStatus.fromCode(order.status)) {
                    OrderStatus.PAID -> AppColors.StatusSuccess
                    OrderStatus.CANCELLED -> AppColors.StatusError
                    else -> AppColors.TextSecondary
                },
            )
        }
        Text("${order.items.size} товаров", color = AppColors.TextSecondary)
        order.totalAmount?.let { Text("Сумма: ${formatPrice(it)}", color = AppColors.AccentPrimary) }
        order.createdAt?.let { Text(it, color = AppColors.TextSecondary) }
    }
}
