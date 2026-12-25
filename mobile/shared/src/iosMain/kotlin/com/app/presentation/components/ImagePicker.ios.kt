package com.app.presentation.components

import androidx.compose.runtime.Composable

@Composable
actual fun rememberImagePicker(onPicked: (PickedImage) -> Unit): ImagePickerActions {
    return ImagePickerActions(
        pickFromGallery = { },
        takePhoto = { },
    )
}
