package com.app.presentation.screens.cart

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.app.data.config.FeatureFlags
import com.app.domain.models.Product
import com.app.presentation.components.ErrorState
import com.app.presentation.components.LoadingIndicator
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.components.UiState
import com.app.presentation.components.formatPrice
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.viewmodels.ProductViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ProductScreen(
    productId: String,
    onAddToCart: () -> Unit,
    onBack: () -> Unit,
    onCreditsClick: () -> Unit = {},
) {
    val viewModel: ProductViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(productId) { viewModel.load(productId) }

    Box(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            NestedTopAppBar(title = "Детали товара", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)

            when (val s = state) {
                is UiState.Idle,
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingIndicator()
                    }
                }
                is UiState.Error -> {
                    ErrorState(message = s.message, onRetry = { viewModel.load(productId) }, modifier = Modifier.fillMaxSize())
                }
                is UiState.Content -> {
                    ProductDetailsContent(product = s.data)
                }
            }
        }

        if (state is UiState.Content) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xFF141313).copy(alpha = 0.95f), Color(0xFF141313)),
                            startY = 0f
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 24.dp)
            ) {
                val purchaseUrl = (state as? UiState.Content)?.data?.purchaseUrl
                if (FeatureFlags.SHOPPING_CART_ENABLED) {
                    PrimaryButton(
                        text = "Добавить в корзину",
                        icon = Icons.Filled.ShoppingCart,
                        onClick = onAddToCart,
                        fullMax = true
                    )
                } else if (!purchaseUrl.isNullOrBlank()) {
                    PrimaryButton(
                        text = "Купить в маркетплейсе",
                        icon = Icons.Filled.Storefront,
                        onClick = { uriHandler.openUri(purchaseUrl) },
                        fullMax = true
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductDetailsContent(product: Product) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.85f)
                .clip(RoundedCornerShape(24.dp))
                .background(AppColors.SurfaceContainer)
                .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
        ) {
            AsyncImage(
                model = product.imageUrl ?: "https://example.com/placeholder.jpg",
                contentDescription = product.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Box(modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.4f)), startY = 300f)
            ))

            // IN STOCK badge — фаза 2
            // if (product.inStock) {
            //     Row(
            //         verticalAlignment = Alignment.CenterVertically,
            //         modifier = Modifier
            //             .align(Alignment.TopEnd)
            //             .padding(16.dp)
            //             .clip(RoundedCornerShape(AppRadius.full))
            //             .background(Color(0xFF141313).copy(alpha = 0.8f))
            //             .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(AppRadius.full))
            //             .padding(horizontal = 10.dp, vertical = 6.dp)
            //     ) {
            //         Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(AppColors.StatusSuccess))
            //         Spacer(Modifier.width(6.dp))
            //         Text(
            //             text = "IN STOCK",
            //             color = Color.White,
            //             fontSize = 10.sp,
            //             fontFamily = FontFamily.Monospace,
            //             fontWeight = FontWeight.Bold,
            //             letterSpacing = 1.sp
            //         )
            //     }
            // }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = product.name,
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 34.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = product.price?.let { formatPrice(it) } ?: "Цена по запросу",
                    color = AppColors.AccentPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = "ИИ-визуализация по характеристикам товара. Реальные параметры могут отличаться " +
                "в зависимости от партии производителя. Точные данные — на сайте продавца.",
            color = AppColors.TextSecondary,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1C1B1B))
                .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Описание", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = product.description ?: "Описание товара отсутствует.",
                    color = AppColors.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Характеристики", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CharacteristicCard(
                    icon = Icons.Filled.ColorLens,
                    label = "Цвет",
                    value = product.color ?: "По фото",
                    modifier = Modifier.weight(1f)
                )
                CharacteristicCard(
                    icon = Icons.Filled.Texture,
                    label = "Материал",
                    value = product.material ?: "Премиум",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CharacteristicCard(
                    icon = Icons.Filled.Chair,
                    label = "Стиль",
                    value = product.style ?: product.category,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CharacteristicCard(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(84.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = AppColors.TextSecondary, modifier = Modifier.size(14.dp))
                Text(
                    text = label.uppercase(),
                    color = AppColors.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp
                )
            }
            Text(
                text = value,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

