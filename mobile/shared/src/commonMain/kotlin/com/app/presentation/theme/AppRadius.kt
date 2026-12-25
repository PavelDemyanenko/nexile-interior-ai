package com.app.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Скругления углов дизайн-системы Deep Tech Noir (каноничные значения из UX spec v8.0).
 */
object AppRadius {
    val sm = 4.dp
    val lg = 8.dp
    val xl = 12.dp
    val x2xl = 16.dp
    val x3xl = 24.dp
    val full = 9999.dp
}

val appShapes = Shapes(
    small = RoundedCornerShape(AppRadius.sm),
    medium = RoundedCornerShape(AppRadius.lg),
    large = RoundedCornerShape(AppRadius.xl),
    extraLarge = RoundedCornerShape(AppRadius.x2xl),
)

/** Позволяет явно задать скругление карточек/панелей. */
fun cardShape() = RoundedCornerShape(AppRadius.xl)
fun bigCardShape() = RoundedCornerShape(AppRadius.x2xl)
fun heroShape() = RoundedCornerShape(AppRadius.x3xl)
