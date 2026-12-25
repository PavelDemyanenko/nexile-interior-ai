package com.app.presentation.screens.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.presentation.components.LoadingIndicator
import com.app.presentation.components.UiState
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.viewmodels.SplashViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Splash-экран: анимированный логотип + проверка сессии → авто-переход.
 */
@Composable
fun SplashScreen(onContinue: (Boolean) -> Unit) {
    val viewModel: SplashViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.checkSession() }
    LaunchedEffect(state) {
        when (val s = state) {
            is UiState.Content -> onContinue(s.data)
            is UiState.Error -> onContinue(false)
            else -> Unit
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(AppColors.Background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                modifier = Modifier.size(80.dp).clip(RoundedCornerShape(AppRadius.x2xl))
                    .background(Brush.linearGradient(listOf(AppColors.AccentPrimary, AppColors.AccentSecondary))),
                contentAlignment = Alignment.Center,
            ) {
                Text("AI", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.size(16.dp))
            Text("Interior AI", color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
            Text("Дизайн интерьера за 5 секунд", color = AppColors.TextSecondary)
            Spacer(Modifier.size(32.dp))
            LoadingIndicator()
        }
    }
}