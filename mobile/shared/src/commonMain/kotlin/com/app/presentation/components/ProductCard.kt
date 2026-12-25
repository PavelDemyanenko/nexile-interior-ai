package com.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.app.domain.models.Product
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius

/**
 * Карточка товара в карусели результата/маркетплейса.
 * + — кнопка «Добавить в корзину».
 */
@Composable
fun ProductCard(
    product: Product,
    onAddToCart: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showAddButton: Boolean = true,
) {
    Column(
        modifier = modifier
            .width(160.dp)
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(AppColors.SurfaceContainer)
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(AppRadius.lg))
                .background(AppColors.SurfaceContainerHigh),
            contentAlignment = Alignment.BottomEnd,
        ) {
            if (product.imageUrl != null) {
                AsyncImage(
                    model = product.imageUrl,
                    contentDescription = product.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(
                "ИИ-визуализация",
                color = Color.White,
                fontSize = 9.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (showAddButton) {
                Box(
                    modifier = Modifier.padding(6.dp).size(28.dp).clip(RoundedCornerShape(50)
                    ).background(AppColors.AccentPrimary).clickable(onClick = onAddToCart),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "В корзину", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(product.name, color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold, maxLines = 1)
        product.price?.let { Text(formatPrice(it), color = AppColors.AccentPrimary, fontWeight = FontWeight.SemiBold) }
    }
}

/**
 * Приблизительная цена товара: округляем вниз (до 10 ₽ ниже 1000 ₽, иначе до 100 ₽) и пишем «от» -
 * цены на витрине справочные и могут отличаться у продавца. Только для цен товаров каталога;
 * цены подписок/пакетов приходят готовой подписью из провайдер и остаются точными.
 */
fun formatPrice(price: Double): String {
    val step = if (price < 1000) 10L else 100L
    val rounded = (price.toLong() / step) * step
    val intPart = rounded.toString()
    val formatted = buildString {
        for (i in intPart.indices) {
            if (i > 0 && (intPart.length - i) % 3 == 0) append(' ')
            append(intPart[i])
        }
    }
    return "от $formatted ₽"
}
