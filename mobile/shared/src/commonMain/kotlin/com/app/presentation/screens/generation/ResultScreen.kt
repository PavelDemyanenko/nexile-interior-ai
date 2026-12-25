package com.app.presentation.screens.generation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CurrencyRuble
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.app.data.config.FeatureFlags
import com.app.domain.models.DesignResult
import com.app.domain.models.Product
import com.app.presentation.components.ComparisonSlider
import com.app.presentation.components.ErrorState
import com.app.presentation.components.LoadingIndicator
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.UiState
import com.app.presentation.components.formatPrice
import com.app.presentation.components.rememberImageDownloader
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.viewmodels.ResultViewModel
import com.app.presentation.viewmodels.isValidEmail
import kotlin.time.Clock
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ResultScreen(
    taskId: String,
    onBuyAll: () -> Unit,
    onProductClick: (String) -> Unit,
    onBack: () -> Unit,
    onCreditsClick: () -> Unit = {},
    onRegisterClick: () -> Unit = {},
) {
    val viewModel: ResultViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sendState by viewModel.sendState.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    val showEmailButton by viewModel.showEmailButton.collectAsStateWithLifecycle()

    var downloadState by remember { mutableStateOf<DownloadState>(DownloadState.Idle) }
    val imageDownloader = rememberImageDownloader { success ->
        downloadState = if (success) DownloadState.Done else DownloadState.Error
    }
    LaunchedEffect(downloadState) {
        if (downloadState == DownloadState.Done || downloadState == DownloadState.Error) {
            kotlinx.coroutines.delay(2000)
            downloadState = DownloadState.Idle
        }
    }

    LaunchedEffect(taskId) { viewModel.load(taskId) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            NestedTopAppBar(title = "Результат", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)

            when (val s = state) {
                is UiState.Idle,
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingIndicator()
                    }
                }
                is UiState.Error -> {
                    ErrorState(message = s.message, onRetry = { viewModel.retry(taskId) }, modifier = Modifier.fillMaxSize())
                }
                is UiState.Content -> {
                    ResultContent(
                        data = s.data,
                        onBuyAll = onBuyAll,
                        onProductClick = onProductClick,
                        onSendEmail = { viewModel.sendListToEmail(taskId) },
                        sendState = sendState,
                    )
                }
            }
        }

        if (state is UiState.Content) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xFF141313).copy(alpha = 0.95f), Color(0xFF141313)),
                            startY = 0f
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val finalImageUrl = (state as? UiState.Content)?.data?.finalImagePath
                    val isEmailPhase = !FeatureFlags.SHOPPING_CART_ENABLED
                    val showSecondButton = !isEmailPhase || showEmailButton
                    Button(
                        onClick = {
                            if (finalImageUrl != null && downloadState != DownloadState.Downloading) {
                                downloadState = DownloadState.Downloading
                                val filename = "interior_ai_${Clock.System.now().toEpochMilliseconds()}.jpg"
                                imageDownloader.downloadImage(finalImageUrl, filename)
                            }
                        },
                        enabled = finalImageUrl != null && downloadState != DownloadState.Downloading,
                        modifier = Modifier
                            .weight(if (showSecondButton) 0.45f else 1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(AppRadius.lg),
                        // Тот же акцентный градиент, что у кнопки "Купить всё"/"Список на почту" —
                        // это основное действие на экране результата, не второстепенное.
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    brush = Brush.linearGradient(
                                        listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)
                                    ),
                                    shape = RoundedCornerShape(AppRadius.lg),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                val downloadText = when (downloadState) {
                                    DownloadState.Downloading -> "Скачивание..."
                                    DownloadState.Done -> "Сохранено ✓"
                                    DownloadState.Error -> "Ошибка"
                                    DownloadState.Idle -> "Скачать HD"
                                }
                                Text(downloadText, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    if (showSecondButton) {
                        val hasProducts = (state as? UiState.Content)?.data?.products?.isNotEmpty() == true
                        val sendInFlight = sendState is ResultViewModel.SendState.Sending || sendState is ResultViewModel.SendState.Sent
                        Button(
                            onClick = {
                                if (!isEmailPhase) onBuyAll()
                                else viewModel.sendListToEmail(taskId)
                            },
                            enabled = !sendInFlight && (!isEmailPhase || hasProducts),
                            modifier = Modifier
                                .weight(0.55f)
                                .height(52.dp),
                            shape = RoundedCornerShape(AppRadius.lg),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        brush = Brush.linearGradient(
                                            listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)
                                        ),
                                        shape = RoundedCornerShape(AppRadius.lg),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    val icon = if (isEmailPhase) Icons.Filled.MailOutline else Icons.Filled.ShoppingCart
                                    val text = when {
                                        !isEmailPhase -> "Купить всё"
                                        sendState is ResultViewModel.SendState.Sending -> "Отправка..."
                                        sendState is ResultViewModel.SendState.Sent -> "Отправлено ✓"
                                        else -> "Список на почту"
                                    }

                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = text,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    var guestPromptDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(sendState) {
        if (sendState !is ResultViewModel.SendState.EmailRequired) guestPromptDismissed = false
    }

    if (sendState is ResultViewModel.SendState.EmailRequired) {
        if (viewModel.isGuest && !guestPromptDismissed) {
            AlertDialog(
                onDismissRequest = { viewModel.resetSendState() },
                title = { Text("Сохраните свой прогресс", color = Color.White) },
                text = {
                    Text(
                        "Гостевая сессия временная. Зарегистрируйтесь, чтобы получать список товаров на свой постоянный email и не терять историю дизайнов.",
                        color = AppColors.TextSecondary,
                    )
                },
                containerColor = AppColors.SurfaceContainer,
                confirmButton = {
                    TextButton(onClick = { guestPromptDismissed = true; onRegisterClick() }) {
                        Text("Зарегистрироваться", color = AppColors.AccentPrimary)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { guestPromptDismissed = true }) {
                        Text("Продолжить как гость", color = AppColors.TextSecondary)
                    }
                },
            )
        } else {
            EmailInputDialog(
                onDismiss = { viewModel.resetSendState() },
                onSubmit = { email -> viewModel.sendListToEmail(taskId, email) },
            )
        }
    }

    val currentSendState = sendState
    if (currentSendState is ResultViewModel.SendState.Error) {
        AlertDialog(
            onDismissRequest = { viewModel.resetSendState() },
            title = { Text("Не удалось отправить", color = Color.White) },
            text = { Text(currentSendState.message, color = AppColors.TextSecondary) },
            containerColor = AppColors.SurfaceContainer,
            confirmButton = {
                TextButton(onClick = { viewModel.resetSendState() }) {
                    Text("Понятно", color = AppColors.AccentPrimary)
                }
            },
        )
    }
}

@Composable
private fun ResultContent(
    data: DesignResult,
    onBuyAll: () -> Unit,
    onProductClick: (String) -> Unit,
    onSendEmail: () -> Unit,
    sendState: ResultViewModel.SendState,
) {
    // Товары, которых нет на картинке (visibleInImage == false), остаются в предложении отдельным блоком «Рекомендуем».
    val inDesignProducts = data.products.filter { it.visibleInImage != false }
    val recommendedProducts = data.products.filter { it.visibleInImage == false }
    val totalPrice = inDesignProducts.mapNotNull { it.price }.sum()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 120.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(AppColors.SurfaceMuted)
        ) {
            if (data.finalImagePath != null) {
                // No aspectRatio/fillMaxSize here - ComparisonSlider sizes itself to the "before"
                // photo's real aspect ratio so it never gets cropped.
                ComparisonSlider(
                    beforeUrl = data.originalImagePath ?: data.finalImagePath,
                    afterUrl = data.finalImagePath,
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                // "Дизайн интерьера" — тот же общий фолбэк, что и на бэкенде
                // (DesignResponse.buildDescription), а не придуманное конкретное
                // название стиля, которое могло и не совпасть с реальным.
                text = data.presetName ?: data.style ?: "Дизайн интерьера",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )

            if (data.mood != null) {
                Text(
                    text = data.mood,
                    color = AppColors.TextSecondary,
                    fontSize = 14.sp,
                )
            }

            if (data.colorPalette.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                ) {
                    val paletteToDraw = if (data.colorPalette.first().contains("—")) {
                        data.colorPalette.map { it.substringBefore("—").trim() }
                    } else {
                        data.colorPalette
                    }

                    paletteToDraw.take(4).forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseColor(hex))
                                .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape)
                        )
                    }
                }
            }

            if (totalPrice > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(AppColors.SurfaceContainerHigh)
                                .border(1.dp, AppColors.BorderSubtle, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CurrencyRuble,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Spacer(Modifier.width(14.dp))

                        Column {
                            Text(
                                text = "ОЦЕНКА СТОИМОСТИ",
                                color = AppColors.TextSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 1.sp,
                            )
                            Text(
                                // Не только мебель - в подборку попадают и декор/текстиль/свет,
                                // поэтому нейтральное "Товары", а не "Мебель".
                                text = "Рекомендации из дизайна: ${formatPrice(totalPrice)}",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))

        if (inDesignProducts.isNotEmpty() || data.products.isEmpty()) {
            Text(
                text = "Рекомендации из дизайна",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            )
        }

        if (data.products.isEmpty()) {
            // Раньше здесь бесконечно висели SkeletonCard-заглушки, как будто товары
            // ещё грузятся — на деле для этого дизайна их просто не подобрали.
            Text(
                text = "Товары не подобраны",
                color = AppColors.TextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        } else {
            if (inDesignProducts.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(inDesignProducts, key = { it.id }) { product ->
                        ResultProductCard(
                            product = product,
                            onClick = { onProductClick(product.id) }
                        )
                    }
                }
            }

            if (recommendedProducts.isNotEmpty()) {
                if (inDesignProducts.isNotEmpty()) Spacer(Modifier.height(28.dp))
                Text(
                    text = "Рекомендуем к этому стилю",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                )
                Text(
                    text = "Не попали на картинку, но подходят к дизайну",
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(recommendedProducts, key = { it.id }) { product ->
                        ResultProductCard(
                            product = product,
                            onClick = { onProductClick(product.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultProductCard(
    product: Product,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(160.dp)
            .height(220.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(Color.White.copy(alpha = 0.05f))
            ) {
                if (!product.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = product.imageUrl,
                        contentDescription = product.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                Text(
                    text = product.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )

                Spacer(Modifier.weight(1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = product.price?.let { formatPrice(it) } ?: "— ₽",
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )

                    if (FeatureFlags.SHOPPING_CART_ENABLED) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmailInputDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var email by remember { mutableStateOf("") }
    val isValid = email.isNotBlank() && isValidEmail(email)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Введите email", color = Color.White) },
        text = {
            Column {
                Text("На этот адрес мы отправим подборку товаров со ссылками на маркетплейсы.", color = AppColors.TextSecondary)
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    placeholder = { Text("email") },
                    singleLine = true,
                    isError = email.isNotBlank() && !isValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (email.isNotBlank() && !isValid) {
                    Spacer(Modifier.height(4.dp))
                    Text("Некорректный формат email", color = AppColors.AccentPrimary, fontSize = 12.sp)
                }
            }
        },
        containerColor = AppColors.SurfaceContainer,
        confirmButton = {
            TextButton(onClick = { onSubmit(email) }, enabled = isValid) {
                Text("Отправить", color = AppColors.AccentPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = AppColors.TextSecondary)
            }
        },
    )
}

private enum class DownloadState { Idle, Downloading, Done, Error }

private fun parseColor(hex: String): Color {
    return try {
        val clean = hex.removePrefix("#").trim()
        val colorInt = when (clean.length) {
            6 -> "FF$clean".toLong(16)
            8 -> clean.toLong(16)
            else -> 0xFF2A2A2A
        }
        Color(colorInt)
    } catch (_: Exception) {
        Color(0xFF2A2A2A)
    }
}
