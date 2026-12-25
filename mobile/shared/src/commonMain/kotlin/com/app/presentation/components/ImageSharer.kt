package com.app.presentation.components

import androidx.compose.runtime.Composable

class ImageSharerActions(
    val share: (url: String, text: String) -> Unit,
)

@Composable
expect fun rememberImageSharer(
    onResult: (success: Boolean) -> Unit,
): ImageSharerActions
