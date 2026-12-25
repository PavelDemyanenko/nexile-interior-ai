package com.app.presentation.components

import androidx.compose.runtime.Composable

data class PickedImage(
    val displayPath: String,
    val bytes: ByteArray,
    val contentType: String,
)

class ImagePickerActions(
    val pickFromGallery: () -> Unit,
    val takePhoto: () -> Unit,
)

@Composable
expect fun rememberImagePicker(onPicked: (PickedImage) -> Unit): ImagePickerActions
