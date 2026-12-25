package com.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.presentation.theme.AppColors

/**
 * Карточка для гостя: пояснение, что доступно только после входа, и две равные кнопки -
 * «Войти» (основная) и «Создать аккаунт». Одинаково используется в профиле, галерее и на экране тарифов.
 */
@Composable
fun GuestAuthPrompt(
    text: String,
    onSignIn: () -> Unit,
    onRegister: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Вы вошли как гость",
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(text, color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 22.sp)
        PrimaryButton(text = "Войти", onClick = onSignIn, fullMax = true)
        SecondaryButton(text = "Создать аккаунт", onClick = onRegister, fullMax = true, modifier = Modifier.padding(horizontal = 24.dp))
    }
}
