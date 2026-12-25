package com.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius

/**
 * Диалог подтверждения деструктивного действия (glass-panel).
 * @param title заголовок (напр. «Удалить товар?»)
 * @param confirmText текст кнопки подтверждения («Удалить»)
 * @param dismissText текст кнопки отмены («Отмена»)
 */
@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = AppColors.StatusError, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissText, color = AppColors.OnSurfaceVariant)
            }
        },
        containerColor = AppColors.SurfaceContainerHigh,
        titleContentColor = AppColors.OnSurface,
        shape = RoundedCornerShape(AppRadius.x2xl),
    )
}