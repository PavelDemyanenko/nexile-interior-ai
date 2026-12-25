package com.app.presentation.screens.generation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.data.models.TaskStatus
import com.app.presentation.components.MainTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.components.SecondaryButton
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.viewmodels.ProcessingState
import com.app.presentation.viewmodels.ProcessingViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ProcessingScreen(
    taskId: String,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit = {},
    onMinimize: () -> Unit = {},
    onCreditsClick: () -> Unit = {},
) {
    val viewModel: ProcessingViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    val isAwaitingOperator = (state as? ProcessingState.Progress)?.status == TaskStatus.AWAITING_OPERATOR

    LaunchedEffect(taskId) { viewModel.start(taskId) }
    LaunchedEffect(state) {
        if (state is ProcessingState.Completed) onComplete()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
    ) {
        MainTopAppBar(credits = credits ?: 0, onCreditsClick = onCreditsClick)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (val s = state) {
                // Explicit Idle handling: before the server's first status arrives, we don't
                // yet know if this is an AI or manual generation - showing the AI progress
                // card (with its wrong spinner/copy) here was a one-frame flash bug.
                is ProcessingState.Idle -> {
                    CircularProgressIndicator(
                        color = AppColors.AccentPrimary,
                        modifier = Modifier.size(48.dp)
                    )
                }

                is ProcessingState.Progress -> {
                    val progress = s.result?.progress ?: 0
                    val status = s.status
                    val message = s.result?.description

                    ProcessingGlassCard(
                        progress = progress,
                        status = status,
                        message = message,
                    )
                }

                is ProcessingState.Completed -> {
                    ProcessingGlassCard(
                        progress = 100,
                        status = TaskStatus.COMPLETED,
                        message = null,
                    )
                }

                is ProcessingState.Failed -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        val isPlanLimit = s.errorCode in setOf("PROC_3006", "PROC_3007", "PROC_3008")
                        Text(
                            if (isPlanLimit) "Недоступно на вашем тарифе" else "Генерация не удалась",
                            color = AppColors.StatusError,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(s.error, color = AppColors.TextSecondary, textAlign = TextAlign.Center)
                        if (s.creditsRefunded) {
                            Text("Кредиты возвращены на ваш счёт", color = AppColors.AccentPrimary)
                        }
                        Spacer(Modifier.size(8.dp))
                        if (isPlanLimit) {
                            PrimaryButton(text = "Улучшить тариф", onClick = onCreditsClick, fullMax = true)
                        } else {
                            PrimaryButton(text = "Повторить", onClick = {
                                viewModel.retry()
                                onRetry()
                            }, fullMax = true)
                        }
                        SecondaryButton(text = "Отмена", onClick = {
                            viewModel.stop()
                            onCancel()
                        }, fullMax = true)
                    }
                }

                is ProcessingState.NetworkError -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text("Нет соединения", color = AppColors.StatusError, fontWeight = FontWeight.SemiBold)
                        Text(s.error, color = AppColors.TextSecondary, textAlign = TextAlign.Center)
                        Text("Проверьте подключение к интернету", color = AppColors.TextSecondary)
                        Spacer(Modifier.size(8.dp))
                        PrimaryButton(text = "Повторить", onClick = { viewModel.retry() }, fullMax = true)
                        SecondaryButton(text = "Отмена", onClick = {
                            viewModel.stop()
                            onCancel()
                        }, fullMax = true)
                    }
                }
            }
        }

        if (state is ProcessingState.Progress || state is ProcessingState.Idle) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xFF141313).copy(alpha = 0.95f), Color(0xFF141313)),
                            startY = 0f
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 24.dp)
            ) {
                // Button only renders once the status is actually known (Progress) - during
                // Idle we don't yet know "Свернуть и ждать" vs "Можно закрыть", and a
                // same-sized Spacer keeps the bottom edge from jumping when it does appear.
                if (state is ProcessingState.Progress) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .background(Brush.linearGradient(listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)))
                            .clickable(onClick = onMinimize),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Remove,
                                contentDescription = "Свернуть",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                // Ручная генерация может занять часы — задача не переживёт
                                // выгрузку приложения из памяти (TaskStorage не персистентный),
                                // поэтому не обещаем продолжения именно на этом экране.
                                text = if (isAwaitingOperator) "МОЖНО ЗАКРЫТЬ — МЫ УВЕДОМИМ" else "СВЕРНУТЬ И ЖДАТЬ",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.fillMaxWidth().height(56.dp))
                }
            }
        }
    }
}

@Composable
private fun ProcessingGlassCard(
    progress: Int,
    status: TaskStatus,
    message: String?,
) {
    val estimatedSeconds = ((100 - progress) * 0.15).toInt().coerceAtLeast(1)

    // Manual (operator-fulfilled) generations have no percentage/ETA and no client-side
    // cancel semantics - the request just sits with a human, so the ring/percent/cancel
    // UI built for the AI progress steps would be misleading here.
    val isAwaitingOperator = status == TaskStatus.AWAITING_OPERATOR

    val animatedProgress by animateFloatAsState(
        targetValue = progress / 100f,
        animationSpec = tween(durationMillis = 1200, easing = LinearOutSlowInEasing),
        label = "progressAnim"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val iconAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "iconAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF1C1B1B).copy(alpha = 0.8f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(28.dp))
            .padding(horizontal = 24.dp, vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(160.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!isAwaitingOperator) {
                    CircularProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier.fillMaxSize(),
                        color = Color.White.copy(alpha = 0.05f),
                        strokeWidth = 12.dp,
                    )

                    val currentProgress = maxOf(0.02f, animatedProgress)
                    CircularProgressIndicator(
                        progress = { currentProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = AppColors.AccentPrimary,
                        strokeWidth = 12.dp,
                        strokeCap = StrokeCap.Round,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isAwaitingOperator) Icons.Filled.HourglassBottom else Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = AppColors.AccentPrimary.copy(alpha = iconAlpha),
                        modifier = Modifier.size(if (isAwaitingOperator) 48.dp else 32.dp)
                    )
                    if (!isAwaitingOperator) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "$progress%",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            // Сервер шлёт стартовое сообщение на английском ("Task started") - показываем по-русски.
            val localizedMessage = message?.let { if (it.equals("Task started", ignoreCase = true)) "Задача запущена" else it }
            val statusText = localizedMessage ?: when (status) {
                TaskStatus.PENDING -> "Ожидание в очереди..."
                TaskStatus.PROCESSING -> "Обработка..."
                TaskStatus.RELAX -> "Фоновая генерация..."
                TaskStatus.AWAITING_OPERATOR -> "Ваш дизайн уже в работе..."
                TaskStatus.COMPLETED -> "Завершение..."
                else -> "Обработка..."
            }

            Text(
                text = statusText,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            if (progress < 100 && status != TaskStatus.PENDING && !isAwaitingOperator) {
                Text(
                    text = "Осталось около $estimatedSeconds сек",
                    color = AppColors.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}
