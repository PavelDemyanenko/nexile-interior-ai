package com.app.presentation.screens.generation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.data.models.CUSTOM_PROMPT_MAX_LENGTH
import com.app.data.models.GenerationMode
import com.app.data.models.Resolution
import com.app.data.models.limitCustomPrompt
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.SettingToggleRow
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import org.koin.compose.koinInject
import com.app.domain.repository.BillingRepository
import com.app.presentation.viewmodels.RefineSettingsViewModel
import com.app.presentation.viewmodels.PresetColorItem
import com.app.presentation.viewmodels.PhotoUploadViewModel
import com.app.presentation.viewmodels.RefineSettingsData
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelStoreOwner

@Composable
fun RefineSettingsScreen(
    imagePath: String,
    onApply: () -> Unit,
    onBack: () -> Unit,
    presetSlug: String? = null,
    photoUploadViewModelStoreOwner: ViewModelStoreOwner,
    onCreditsClick: () -> Unit = {},
) {
    val photoUploadViewModel: PhotoUploadViewModel = koinViewModel(
        viewModelStoreOwner = photoUploadViewModelStoreOwner
    )
    val savedRefine = photoUploadViewModel.state.value.refineSettings

    var keepFlooring by remember { mutableStateOf(savedRefine?.keepFlooring ?: true) }
    var keepWallColor by remember { mutableStateOf(savedRefine?.keepWallColor ?: false) }
    var selectedColorIndex by remember { mutableStateOf(savedRefine?.selectedColorIndex ?: 0) }
    var vegetationDensity by remember { mutableFloatStateOf(savedRefine?.vegetationDensity ?: 40f) }
    var lightingIntensity by remember { mutableFloatStateOf(savedRefine?.lightingIntensity ?: 85f) }
    var customPrompt by remember { mutableStateOf(savedRefine?.customPrompt ?: "") }

    val billingRepository: BillingRepository = koinInject()
    val credits by billingRepository.balance.collectAsState()

    val refineViewModel: RefineSettingsViewModel = koinViewModel()
    val refineState by refineViewModel.state.collectAsState()
    LaunchedEffect(presetSlug) { refineViewModel.loadPreset(presetSlug) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            NestedTopAppBar(
                title = "",
                onBack = onBack,
                credits = credits ?: 0,
                onCreditsClick = onCreditsClick
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column {
                    Text(
                        text = "Уточнение настроек",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        lineHeight = 36.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Настройте параметры генерации для идеального совпадения с вашей идеей.",
                        color = AppColors.TextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }

                SettingsCard(title = "Сохранение элементов", icon = Icons.Filled.Layers) {
                    SettingToggleRow(
                        title = "Сохранить текущий пол",
                        subtitle = "Оставить текущий материал и цвет пола.",
                        checked = keepFlooring,
                        onCheckedChange = { keepFlooring = it }
                    )
                    Spacer(Modifier.height(16.dp))
                    SettingToggleRow(
                        title = "Сохранить цвет стен",
                        subtitle = "Не изменять основную краску или обои.",
                        checked = keepWallColor,
                        onCheckedChange = { keepWallColor = it }
                    )
                }

                SettingsCard(title = "Атмосфера", icon = Icons.Filled.ColorLens) {
                    SettingsLabel("ДОМИНИРУЮЩИЙ ЦВЕТ")
                    Spacer(Modifier.height(12.dp))
                    val colors = refineState.colors
                    if (colors.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            colors.take(4).forEachIndexed { index, color ->
                                PresetColorButton(
                                    color = color,
                                    selected = selectedColorIndex == index,
                                    onClick = { selectedColorIndex = index },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    SettingsSliderRow(
                        label = "ОЗЕЛЕНЕНИЕ",
                        value = vegetationDensity,
                        onValueChange = { vegetationDensity = it }
                    )

                    Spacer(Modifier.height(16.dp))

                    SettingsSliderRow(
                        label = "ОСВЕЩЕНИЕ",
                        value = lightingIntensity,
                        onValueChange = { lightingIntensity = it }
                    )
                }

                SettingsCard(title = "Специальные инструкции", icon = Icons.Filled.EditNote) {
                    OutlinedTextField(
                        value = customPrompt,
                        onValueChange = { customPrompt = limitCustomPrompt(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp),
                        supportingText = {
                            Text(
                                text = "${customPrompt.length}/$CUSTOM_PROMPT_MAX_LENGTH",
                                color = if (customPrompt.length >= CUSTOM_PROMPT_MAX_LENGTH) AppColors.StatusError else AppColors.TextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.End
                            )
                        },
                        placeholder = {
                            Text(
                                "Например: 'Добавить кота на диван' или 'Сделать освещение как солнечным осенним днем...'",
                                color = AppColors.TextSecondary,
                                fontSize = 14.sp
                            )
                        },
                        shape = RoundedCornerShape(AppRadius.lg),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.White.copy(alpha = 0.03f),
                            unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedIndicatorColor = AppColors.OutlineVariant,
                            unfocusedIndicatorColor = AppColors.BorderSubtle,
                            cursorColor = AppColors.AccentPrimary
                        )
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
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            androidx.compose.material3.Button(
                onClick = {
                    val compiledPrompt = buildString {
                        if (keepFlooring) append("Keep existing flooring. ")
                        if (keepWallColor) append("Keep existing wall color. ")
                        append("Dominant color: ${refineState.colors.getOrNull(selectedColorIndex)?.name ?: "neutral"}. ")
                        append("Vegetation density: ${vegetationDensity.toInt()}%. ")
                        append("Lighting intensity: ${lightingIntensity.toInt()}%. ")
                        if (customPrompt.isNotBlank()) append(customPrompt)
                    }.trim()

                    photoUploadViewModel.setRefineSettings(
                        RefineSettingsData(
                            keepFlooring = keepFlooring,
                            keepWallColor = keepWallColor,
                            selectedColorIndex = selectedColorIndex,
                            vegetationDensity = vegetationDensity,
                            lightingIntensity = lightingIntensity,
                            customPrompt = customPrompt,
                        )
                    )
                    photoUploadViewModel.setCustomPrompt(compiledPrompt.takeIf { it.isNotEmpty() })
                    onApply()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(AppRadius.xl),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.linearGradient(listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)),
                            shape = RoundedCornerShape(AppRadius.xl)
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Применить настройки",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}


@Composable
private fun SettingsLabel(text: String) {
    Text(
        text = text,
        color = AppColors.TextSecondary,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.sp
    )
}

@Composable
private fun SettingsSliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsLabel(label)
            Text(
                text = "${value.toInt()}%",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = AppColors.AccentPrimary,
                inactiveTrackColor = Color(0xFF353434)
            )
        )
    }
}

@Composable
private fun PresetColorButton(
    color: PresetColorItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) Color(0xFF2A2A2A) else Color(0xFF201F1F)
    val borderColor = if (selected) AppColors.AccentPrimary else Color.White.copy(alpha = 0.05f)

    Box(
        modifier = modifier
            .height(72.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(if (selected) 2.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(parseHexColor(color.hex))
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = color.name,
                color = if (selected) Color.White else AppColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                lineHeight = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun parseHexColor(hex: String): Color {
    return try {
        val clean = hex.removePrefix("#")
        Color(("FF$clean").toLong(16))
    } catch (e: Exception) {
        Color.Gray
    }
}
