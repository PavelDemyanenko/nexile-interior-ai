package com.app.presentation.screens.generation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.data.models.GenerationMode
import com.app.data.models.Resolution
import com.app.data.models.computeGenerationCost
import com.app.presentation.components.DropZone
import com.app.presentation.components.DropZoneState
import com.app.presentation.components.FilterChip
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.rememberImagePicker
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.viewmodels.PhotoUploadViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Экран загрузки фото и настройки параметров генерации (Deep Tech Noir).
 */
@Composable
fun PhotoUploadScreen(
    presetSlug: String?,
    onGenerate: (taskId: String) -> Unit,
    onRefine: (String) -> Unit,
    onBack: () -> Unit,
    onCreditsClick: () -> Unit = {},
    onRegisterClick: () -> Unit = {},
) {
    val viewModel: PhotoUploadViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val cost = computeGenerationCost(state.resolution, state.mode, state.isPresetPremium, state.pricing)

    // Measured from the actual bottom overlay below (button + its padding + the nav-bar inset it
    // absorbs), not guessed - a hardcoded bottom padding here previously fell short of the overlay's
    // real height, silently painting over the last scrollable item (FreeManualGenerationCard) with
    // the overlay's opaque gradient. Found via live cloud-backend testing 2026-10-04: the card had
    // correct semantics/bounds but zero visible pixels.
    val density = LocalDensity.current
    var bottomOverlayHeight by remember { mutableStateOf(100.dp) }

    LaunchedEffect(Unit) {
        viewModel.setPresetSlug(presetSlug)
        viewModel.loadCredits()
        viewModel.loadLimits()
        viewModel.loadPricing()
        viewModel.loadFreeManualGenerationEligibility()
    }

    val imagePicker = rememberImagePicker { picked ->
        viewModel.setImage(picked.displayPath, picked.bytes, picked.contentType)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            NestedTopAppBar(
                title = "Загрузите фото",
                onBack = onBack,
                credits = state.credits,
                onCreditsClick = onCreditsClick,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomOverlayHeight),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                DropZone(
                    state = state.dropZone,
                    onPickImage = imagePicker.pickFromGallery,
                    onTakePhoto = imagePicker.takePhoto,
                    onRetry = { viewModel.resetImage() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                )

                if (state.isPresetPremium) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.full))
                            .background(
                                Brush.linearGradient(
                                    listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "ПРЕМИУМ-СТИЛЬ · ЦЕНА ГЕНЕРАЦИИ ×1,5",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        )
                    }
                }

                if (state.customPrompt != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF22C55E))
                            )
                            Text(
                                text = "Кастомные настройки",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { viewModel.clearCustomPrompt() },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = null,
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Сбросить",
                                color = AppColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "РАЗРЕШЕНИЕ",
                        color = AppColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Resolution.entries.forEach { res ->
                            // При бесплатной генерации доступно только 1K — 2K/4K заблокированы
                            // замочком, тап по ним объясняет почему, а не молча ничего не делает.
                            val lockedForFreeGen = state.useFreeManualGeneration && res != Resolution.RES_1K
                            val locked = lockedForFreeGen ||
                                (res == Resolution.RES_4K &&
                                    state.maxResolution != null &&
                                    state.maxResolution != Resolution.RES_4K.code)
                            Box(modifier = Modifier.weight(1f)) {
                                FilterChip(
                                    label = res.code,
                                    selected = state.resolution == res,
                                    onClick = if (lockedForFreeGen) {
                                        { viewModel.onLockedResolutionTapped() }
                                    } else {
                                        { viewModel.setResolution(res) }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    locked = locked,
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "РЕЖИМ ГЕНЕРАЦИИ",
                        color = AppColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GenerationModeCard(
                            mode = GenerationMode.FAST,
                            cost = computeGenerationCost(state.resolution, GenerationMode.FAST, state.isPresetPremium, state.pricing),
                            selected = state.mode == GenerationMode.FAST &&
                                !state.useFreeManualGeneration && !state.usePaidManualGeneration,
                            onClick = { viewModel.setMode(GenerationMode.FAST) },
                        )
                        // RELAX (Google Batch API) скрыт — Google Cloud Billing нельзя подключить
                        // из РФ. PaidManualGenerationCard ниже — его замена: та же RELAX-цена,
                        // просто выполняется оператором вручную вместо Batch API.
                        PaidManualGenerationCard(
                            cost = computeGenerationCost(state.resolution, GenerationMode.RELAX, state.isPresetPremium, state.pricing),
                            selected = state.usePaidManualGeneration,
                            onClick = { viewModel.togglePaidManualGeneration(!state.usePaidManualGeneration) },
                        )
                    }
                }

                if (state.freeManualGenerationAvailable) {
                    FreeManualGenerationCard(
                        selected = state.useFreeManualGeneration,
                        onClick = { viewModel.toggleFreeManualGeneration(!state.useFreeManualGeneration) },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Уточнить настройки",
                        color = AppColors.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clickable {
                                val imgPath = (state.dropZone as? DropZoneState.Loaded)?.imagePath
                                    ?: "https://example.com/room.jpg"
                                onRefine(imgPath)
                            }
                            .padding(8.dp)
                    )
                }
            }
        }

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
                .onSizeChanged { bottomOverlayHeight = with(density) { it.height.toDp() } }
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            val isEnabled = state.canGenerate && !state.isGenerating && !state.isUploading
            val buttonBackground = if (isEnabled) {
                Brush.linearGradient(listOf(AppColors.AccentPrimary, AppColors.AccentSecondary))
            } else {
                SolidColor(AppColors.SurfaceContainerHigh)
            }
            val contentColor = if (isEnabled) Color.White else AppColors.TextSecondary

            androidx.compose.material3.Button(
                onClick = {
                    viewModel.generate(
                        onSuccess = { taskId -> onGenerate(taskId) },
                        onError = { message, _ -> viewModel.setError(message) },
                    )
                },
                enabled = isEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(AppRadius.xl),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(brush = buttonBackground, shape = RoundedCornerShape(AppRadius.xl)),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                state.isUploading -> "Загрузка фото..."
                                state.isGenerating && state.useFreeManualGeneration -> "Отправка..."
                                state.isGenerating -> "Генерация дизайна..."
                                state.useFreeManualGeneration -> "Сгенерировать бесплатно"
                                else -> "Сгенерировать дизайн ($cost CR)"
                            },
                            color = contentColor,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (state.showUpgradePaywall) {
            UpgradePaywallDialog(
                title = "Доступно в тарифе Студия",
                text = "Ultra-HD 4K рендеринг доступен только для премиум-пользователей. Обновите тариф, чтобы создавать дизайны в максимальном качестве.",
                confirmLabel = "Посмотреть тарифы",
                onDismiss = { viewModel.dismissPaywall() },
                onUpgrade = {
                    viewModel.dismissPaywall()
                    onCreditsClick()
                },
            )
        }

        if (state.showCreditsPaywall) {
            UpgradePaywallDialog(
                title = "Недостаточно кредитов",
                text = "Для генерации с текущими настройками нужно $cost CR, а на балансе ${state.credits} CR. Пополните баланс, чтобы продолжить.",
                confirmLabel = "Пополнить баланс",
                onDismiss = { viewModel.dismissCreditsPaywall() },
                onUpgrade = {
                    viewModel.dismissCreditsPaywall()
                    onCreditsClick()
                },
            )
        }

        if (state.showGuestSoftWall) {
            UpgradePaywallDialog(
                title = "Нужна регистрация",
                text = "Гость может смотреть стили и цены. Чтобы создать дизайн, зарегистрируйтесь — первая генерация бесплатно.",
                confirmLabel = "Зарегистрироваться",
                onDismiss = { viewModel.dismissGuestSoftWall() },
                onUpgrade = {
                    viewModel.dismissGuestSoftWall()
                    onRegisterClick()
                },
            )
        }

        if (state.showFreeResolutionUnavailable) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { viewModel.dismissFreeResolutionUnavailable() },
                containerColor = AppColors.SurfaceContainerHigh,
                title = { Text("Недоступно для бесплатной генерации", color = Color.White, fontWeight = FontWeight.Bold) },
                text = { Text("Генерация в 2K и 4K недоступна для бесплатной генерации — доступно только 1K.", color = AppColors.TextSecondary) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { viewModel.dismissFreeResolutionUnavailable() }) {
                        Text("Понятно", color = AppColors.AccentPrimary, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }
    }
}

@Composable
private fun UpgradePaywallDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onUpgrade: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceContainerHigh,
        titleContentColor = Color.White,
        textContentColor = AppColors.TextSecondary,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(text) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onUpgrade) {
                Text(confirmLabel, color = AppColors.AccentPrimary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Отмена", color = AppColors.TextSecondary)
            }
        },
    )
}

/**
 * Точка входа в бесплатную (0 CR) генерацию, которую вручную выполнит дизайнер —
 * тот же визуальный паттерн, что [GenerationModeCard] (кликабельный Box + радио-
 * индикатор + акцентная рамка при выборе), не новый компонент с нуля.
 */
@Composable
private fun FreeManualGenerationCard(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) AppColors.AccentPrimary else Color.White.copy(alpha = 0.1f)
    val containerBg = if (selected) Color(0xFF1C1113) else AppColors.SurfaceContainerLow

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(containerBg)
            .border(if (selected) 2.dp else 1.dp, borderColor, RoundedCornerShape(AppRadius.xl))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(
                            width = 2.dp,
                            color = if (selected) Color.White else AppColors.Outline,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }

                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = if (selected) Color.White else AppColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Бесплатная генерация",
                            color = if (selected) Color.White else AppColors.TextSecondary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = "Обычно занимает дольше, чем AI-генерация",
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * Платная ручная генерация — замена RELAX (Google Batch API), пока нельзя подключить Google
 * Cloud Billing из РФ. В отличие от [FreeManualGenerationCard], не ограничена одним разом на
 * аккаунт и показывает реальную цену (RELAX-формула), поэтому визуально ближе к
 * [GenerationModeCard] (с ценником), не к бесплатной карточке.
 */
@Composable
private fun PaidManualGenerationCard(
    cost: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) AppColors.AccentPrimary else Color.White.copy(alpha = 0.1f)
    val containerBg = if (selected) Color(0xFF1C1113) else AppColors.SurfaceContainerLow

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(containerBg)
            .border(if (selected) 2.dp else 1.dp, borderColor, RoundedCornerShape(AppRadius.xl))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(
                            width = 2.dp,
                            color = if (selected) Color.White else AppColors.Outline,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }

                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HourglassBottom,
                            contentDescription = null,
                            tint = if (selected) Color.White else AppColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Эконом",
                            color = if (selected) Color.White else AppColors.TextSecondary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = "Дольше, чем быстрая генерация",
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            Text(
                text = "$cost CR",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun GenerationModeCard(
    mode: GenerationMode,
    cost: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val isFast = mode == GenerationMode.FAST
    val borderColor = if (selected) AppColors.AccentPrimary else Color.White.copy(alpha = 0.1f)
    val containerBg = if (selected) Color(0xFF1C1113) else AppColors.SurfaceContainerLow

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(containerBg)
            .border(if (selected) 2.dp else 1.dp, borderColor, RoundedCornerShape(AppRadius.xl))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(
                            width = 2.dp,
                            color = if (selected) Color.White else AppColors.Outline,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (isFast) Icons.Filled.AutoAwesome else Icons.Filled.HourglassBottom,
                        contentDescription = null,
                        tint = if (selected) Color.White else AppColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (isFast) "Быстро" else "Эконом",
                        color = if (selected) Color.White else AppColors.TextSecondary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "$cost CR",
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (isFast) {
                    Text(
                        text = "Рекомендуем",
                        color = Color(0xFF3B82F6),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}
