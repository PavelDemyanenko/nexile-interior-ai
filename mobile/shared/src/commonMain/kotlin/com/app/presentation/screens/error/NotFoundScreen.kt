package com.app.presentation.screens.error

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.app.presentation.components.PrimaryButton
import com.app.presentation.theme.AppColors

@Composable
fun NotFoundScreen(onHome: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(AppColors.Background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.material3.Icon(
            Icons.Filled.SearchOff, contentDescription = null, tint = AppColors.TextSecondary,
            modifier = Modifier.padding(16.dp),
        )
        Text("404", color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text("Страница не найдена", color = AppColors.TextSecondary, textAlign = TextAlign.Center)
        androidx.compose.foundation.layout.Spacer(Modifier.padding(24.dp))
        PrimaryButton(text = "На главную", onClick = onHome)
    }
}