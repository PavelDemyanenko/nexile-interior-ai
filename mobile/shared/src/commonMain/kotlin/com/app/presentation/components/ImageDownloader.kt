package com.app.presentation.components

import androidx.compose.runtime.Composable

class ImageDownloaderActions(
    val downloadImage: (url: String, filename: String) -> Unit,
)

@Composable
expect fun rememberImageDownloader(
    onResult: (success: Boolean) -> Unit,
): ImageDownloaderActions
