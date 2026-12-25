package com.app.presentation.screens.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.components.SecondaryButton
import com.app.presentation.components.UiState
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.viewmodels.StoreProductIds
import com.app.presentation.viewmodels.SubscriptionsViewModel
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

// Модели данных для UI (Цены и фичи из макета лендинга)
private data class PlanUiModel(
    val name: String,
    val enumName: String,
    val subtitle: String,
    val price: String,
    val features: List<String>,
    val isPopular: Boolean = false
)

private val plans = listOf(
    PlanUiModel(
        name = "Старт", enumName = "START", subtitle = "Для начинающих дизайнеров", price = "1 390 ₽",
        features = listOf("80 AI-кредитов (CR) в месяц (≈13 быстрых генераций 1K)", "Разрешение до 2K")
    ),
    PlanUiModel(
        name = "Профи", enumName = "PROFI", subtitle = "Оптимально для работы", price = "4 490 ₽",
        features = listOf("300 AI-кредитов (CR) в месяц (≈50 быстрых генераций 1K)", "Разрешение до 2K"),
        isPopular = true
    ),
    PlanUiModel(
        name = "Студия", enumName = "STUDIO", subtitle = "Для команд и агентств", price = "9 090 ₽",
        features = listOf("800 AI-кредитов (CR) в месяц (≈133 быстрых генераций 1K или 80 в 4K)", "Ultra-HD 4K рендеринг")
    )
)

/** Цена тарифа по имени enum'а (START/PROFI/STUDIO) - единый источник правды для [SubscriptionsScreen] и [SubscriptionPaymentScreen]. */
internal fun planPriceLabel(enumName: String, storePrices: Map<String, String> = emptyMap()): String {
    val fallback = plans.firstOrNull { it.enumName == enumName }?.price ?: ""
    val plan = com.app.data.models.Plan.fromName(enumName) ?: return fallback
    val productId = StoreProductIds.forPlan(plan) ?: return fallback
    return storePrices[productId] ?: fallback
}

private data class PackageUiModel(val name: String, val price: String, val credits: String, val desc: String, val productId: String)

private val packages = listOf(
    PackageUiModel("Проба", "990 ₽", "50 CR", "Экспресс-дизайн одной комнаты", StoreProductIds.CREDITS_50),
    PackageUiModel("Оптимум", "2 490 ₽", "150 CR", "Проект квартиры: спальня, гостиная", StoreProductIds.CREDITS_150),
    PackageUiModel("Максимум", "7 500 ₽", "500 CR", "Дизайн дома в 4K + сметы", StoreProductIds.CREDITS_500)
)

@Composable
fun SubscriptionsScreen(
    onBack: () -> Unit,
    onPurchasePlan: (String) -> Unit,
    onRegister: () -> Unit = {},
) {
    val viewModel: SubscriptionsViewModel = koinViewModel()
    val isGuest = org.koin.compose.koinInject<com.app.domain.repository.AuthRepository>().isGuest
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    val activePlan = (state.usage as? UiState.Content)?.data?.plan?.uppercase() ?: "FREE"

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Заголовок "Пакеты кредитов" — индекс для скролла по кнопке "Пополнить"
    val packagesHeaderIndex = 3 + plans.size + 1

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "Тарифы и кредиты", onBack = onBack, credits = credits ?: 0, onCreditsClick = {})

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Карточка текущего баланса
            item {
                BalanceCard(
                    balance = credits ?: 0,
                    onTopUpClick = {
                        // Гость купить не может - сразу ведём на регистрацию, а не к пакетам.
                        if (isGuest) onRegister()
                        else scope.launch { listState.animateScrollToItem(packagesHeaderIndex) }
                    }
                )
            }

            state.error?.let { error ->
                item {
                    Text(error, color = AppColors.StatusError, fontSize = 13.sp)
                }
            }

            // Детальная сводка по квоте текущего периода
            item {
                QuotaDetailCard((state.usage as? UiState.Content)?.data, credits ?: 0)
            }

            // Заголовок "Подписки"
            item {
                Text("Подписки", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }

            // Список тарифов
            items(plans) { plan ->
                SubscriptionCard(
                    plan = plan.copy(price = planPriceLabel(plan.enumName, state.prices)),
                    isActive = plan.enumName == activePlan,
                    onSelect = { if (isGuest) onRegister() else onPurchasePlan(plan.enumName) }
                )
            }

            // Инфо-блок (Гарантия возврата и пояснение)
            item {
                TrustInfoBlock()
            }

            // Заголовок "Пакетов кредитов"
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Пакеты кредитов", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Разовые покупки", color = AppColors.TextSecondary, fontSize = 13.sp)
                }
            }

            // Карусель разовых пакетов
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(packages) { pkg ->
                        CreditPackageCard(
                            pkg = pkg.copy(price = state.prices[pkg.productId] ?: pkg.price),
                            onBuy = { if (isGuest) onRegister() else viewModel.purchaseCreditsPack(pkg.productId) }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Composable
private fun QuotaDetailCard(usage: com.app.data.models.UsageStatsResponse?, walletBalance: Int) {
    if (usage == null) return
    val paid = usage.plan?.uppercase() in setOf("START", "PROFI", "STUDIO")
    val periodEndDate = usage.periodEnd?.substringBefore('T')?.let(::formatIsoDate)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (paid) "Ваш тариф" else "Без подписки", color = AppColors.TextSecondary, fontSize = 13.sp)
            QuotaRow("Баланс", "$walletBalance CR")
            if (paid) {
                QuotaRow("Начисляется в месяц", "${usage.creditsPerMonth} CR")
                QuotaRow("Осталось от подписки", "${usage.creditsRemaining} CR")
                if (periodEndDate != null) {
                    val cancelled = usage.status.equals("CANCELLED", ignoreCase = true)
                    QuotaRow(if (cancelled) "Действует до" else "Следующее продление", periodEndDate)
                    if (cancelled) {
                        Text(
                            "Подписка не продлится и закончится $periodEndDate. Возобновить её можно в магазине приложений.",
                            color = AppColors.StatusError, fontSize = 12.sp, lineHeight = 17.sp
                        )
                    }
                }
                Text(
                    "Неиспользованные кредиты подписки сгорают в конце периода; кредиты из пакетов не сгорают.",
                    color = AppColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp
                )
            } else {
                Text(
                    "Первая генерация бесплатно. Быстрые генерации оплачиваются кредитами из пакетов или входят в подписку.",
                    color = AppColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp
                )
            }
        }
    }
}

/** "2026-10-18" -> "18.10.2026"; любую другую форму возвращает как есть. */
private fun formatIsoDate(iso: String): String {
    val parts = iso.split('-')
    return if (parts.size == 3) "${parts[2]}.${parts[1]}.${parts[0]}" else iso
}

@Composable
private fun QuotaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 14.sp)
        Text(value, color = AppColors.TextSecondary, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun BalanceCard(balance: Int, onTopUpClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        Column {
            Text("Текущий баланс", color = AppColors.TextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatThousands(balance),
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp
                )
                Text(
                    text = " CR",
                    color = Color(0xFF3B82F6),
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp, start = 6.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                text = "Пополнить",
                icon = Icons.Filled.Add,
                onClick = onTopUpClick,
                fullMax = true
            )
        }
    }
}

@Composable
private fun SubscriptionCard(plan: PlanUiModel, isActive: Boolean, onSelect: () -> Unit) {
    val borderColor = if (isActive || plan.isPopular) AppColors.AccentPrimary else Color.White.copy(alpha = 0.1f)
    val bgColor = if (isActive) Color(0xFF241517) else Color(0xFF1C1B1B)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(bgColor)
            .border(if (isActive || plan.isPopular) 2.dp else 1.dp, borderColor, RoundedCornerShape(24.dp))
            .padding(24.dp)
    ) {
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(plan.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(plan.subtitle, color = AppColors.TextSecondary, fontSize = 13.sp)
                }
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(AppColors.AccentPrimary)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Текущий", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Text(plan.price, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(" / мес", color = AppColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
            }

            Spacer(Modifier.height(20.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                plan.features.forEach { feature ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = AppColors.StatusSuccess, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(feature, color = AppColors.OnSurfaceVariant, fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(AppRadius.lg))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(AppRadius.lg)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Активен", color = AppColors.TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            } else if (plan.isPopular) {
                PrimaryButton(text = "Выбрать ${plan.name}", onClick = onSelect, fullMax = true)
            } else {
                SecondaryButton(text = "Выбрать ${plan.name}", onClick = onSelect, fullMax = true)
            }
        }
    }
}

@Composable
private fun TrustInfoBlock() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "На любом тарифе: свой текстовый промпт и премиум-стили (генерация с премиум-стилем стоит ×1,5).\nБыстрая генерация: 6–10 CR (1K/2K/4K). Эконом (вручную): 4–6 CR.\nСписок товаров на почту — всегда 0 CR.\nНеиспользованные кредиты подписки сгорают в конце периода; кредиты из пакетов не сгорают.",
            color = AppColors.TextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(AppRadius.full))
                .border(1.dp, AppColors.StatusError.copy(alpha = 0.5f), RoundedCornerShape(AppRadius.full))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.Shield, contentDescription = null, tint = AppColors.StatusError, modifier = Modifier.size(16.dp))
            Text("Если ИИ выдаст ошибку, мы автоматически вернем кредиты", color = AppColors.OnSurfaceVariant, fontSize = 11.sp)
        }
    }
}

@Composable
private fun CreditPackageCard(pkg: PackageUiModel, onBuy: () -> Unit) {
    Box(
        modifier = Modifier
            .width(160.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
            .clickable(onClick = onBuy)
            .padding(16.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.05f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.AutoAwesomeMotion, contentDescription = null, tint = Color.White)
            }

            Text(pkg.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(pkg.price, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(AppColors.AccentPrimary.copy(alpha = 0.15f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(pkg.credits, color = AppColors.AccentPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }

            Text(
                text = pkg.desc,
                color = AppColors.TextSecondary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp
            )
        }
    }
}

private fun formatThousands(n: Int): String {
    val s = n.toString()
    return buildString {
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) append(' ')
            append(s[i])
        }
    }
}
