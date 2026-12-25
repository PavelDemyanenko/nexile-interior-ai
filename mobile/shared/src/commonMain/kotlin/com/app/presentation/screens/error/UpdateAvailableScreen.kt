package com.app.presentation.screens.error

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.presentation.components.PrimaryButton
import com.app.presentation.theme.AppColors

@Composable
fun UpdateAvailableScreen(onUpdate: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(AppColors.Background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Доступно обновление", color = AppColors.OnSurface, fontWeight = FontWeight.Bold)
        Spacer(Modifier.padding(8.dp))
        Text(
            "Вышла новая версия Interior AI с улучшениями и новыми стилями. Обновите приложение, чтобы получить лучший опыт.",
            color = AppColors.TextSecondary,
        )
        Spacer(Modifier.padding(24.dp))
        PrimaryButton(
            text = "Обновить",
            onClick = onUpdate,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
