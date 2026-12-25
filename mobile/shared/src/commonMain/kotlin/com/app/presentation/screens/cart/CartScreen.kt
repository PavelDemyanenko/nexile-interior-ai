package com.app.presentation.screens.cart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.domain.models.CartItem
import com.app.presentation.components.ConfirmationDialog
import com.app.presentation.components.EmptyState
import com.app.presentation.components.ErrorState
import com.app.presentation.components.ListState
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.components.formatPrice
import com.app.presentation.theme.AppColors
import com.app.presentation.viewmodels.CartViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CartScreen(
    onCheckout: (orderId: String) -> Unit,
    onBack: () -> Unit,
    onCreditsClick: () -> Unit = {},
) {
    val viewModel: CartViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadFromTask("mock-task-id") }

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "Корзина", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)
        when (val items = state.items) {
            is ListState.Loading -> com.app.presentation.components.LoadingIndicator(modifier = Modifier.padding(32.dp))
            is ListState.Empty -> EmptyState(
                icon = Icons.Filled.Remove,
                title = "Ваша корзина ждёт товары",
                description = "Посмотрите наши дизайны",
                modifier = Modifier.fillMaxSize(),
                action = { PrimaryButton(text = "К дизайнам", onClick = onBack) },
            )
            is ListState.Error -> ErrorState(message = items.message, onRetry = { viewModel.loadFromTask("mock-task-id") }, modifier = Modifier.fillMaxSize())
            is ListState.Loaded -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items.items, key = { it.productId }) { item ->
                        CartRow(item = item, onRemove = {
                            state.orderId?.let { oid -> viewModel.showRemoveDialog(oid, item.productId) }
                        })
                    }
                }
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Итого", color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
                        Text(formatPrice(state.totalAmount), color = AppColors.AccentPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.size(16.dp))
                    state.orderId?.let { oid ->
                        PrimaryButton(text = "Перейти к оформлению", onClick = { onCheckout(oid) }, fullMax = true)
                    }
                }
            }
        }

        state.showRemoveDialog?.let { (orderId, itemId) ->
            ConfirmationDialog(
                title = "Удалить товар?",
                message = "Товар будет удалён из корзины",
                confirmText = "Удалить",
                dismissText = "Отмена",
                onConfirm = { viewModel.removeItem(orderId, itemId) },
                onDismiss = { viewModel.hideRemoveDialog() },
            )
        }
    }
}

@Composable
private fun CartRow(item: CartItem, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(item.productName, color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
            Text("Кол-во: ${item.quantity}", color = AppColors.TextSecondary)
            Text(formatPrice(item.price), color = AppColors.AccentPrimary)
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Remove, contentDescription = "Удалить", tint = AppColors.StatusError)
        }
    }
}