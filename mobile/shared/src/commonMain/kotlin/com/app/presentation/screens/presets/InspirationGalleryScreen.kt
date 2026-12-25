package com.app.presentation.screens.presets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.app.presentation.components.LoadingIndicator
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.UiState
import com.app.presentation.theme.AppColors
import com.app.presentation.viewmodels.PresetDetailsViewModel
import org.koin.compose.viewmodel.koinViewModel

private val DEFAULT_GALLERY = listOf(
    "https://lh3.googleusercontent.com/aida-public/AB6AXuAExRfpgQ4RDwqiZxjUF681gcIQtpiVdCSLrOz7qaRV1-aKAvpS0-32djxSQ9k9V_WLAYkqSlGnRrHwmXy-IcRPpwXvKi5rrp4ToPmyFxX1er1MAyo6XAv0WNpdC-O1WeE8-1aoYqJiQhdTTZjw4Y8VkdlgSl8gAW0xccD4PcMx8Ey3EbZuPC9HX-R0t-O3q9a8BEHOnhheQJsgJQxe8ClRgjVG83IEN3jpbvWE0fUJ7vlUvAetcSdF",
    "https://lh3.googleusercontent.com/aida-public/AB6AXuDppQKY76u4aRxaufeFxD8sPbOA2KEDpznQwzfDVMUlUJu4nR2xTrsqFpxocGdKXj-uKQJczZh3aTfrXrrMIYggbMv_3_g8hI9JVCnqQIWNnDwxF_teSbk4iewpi6VGoLyGp6JeWohfPHdMQUbk_VxWlX37gC-xPRrtnj_OJbqTceFAbnADWQ0KkgHsA6eI_hp3p-TrZI1cLCMRKfwVInYSOssYFV911zUmgu56q1yV31_ynImKvlO-",
    "https://lh3.googleusercontent.com/aida-public/AB6AXuBbpIZTEZjtKNtJC8fC651D7Q27Y4pPA7VVhcna5UcaKFOLdNkKGf6AocUD2UeWa8_eHR-UsSijHuldSO9akEEt4Vp7oEraaOfmKRviSjEjpFTl2EURFfCewQsOEz6z5Y9Acp0DkHH9jcW3OJaxVeTGb9hfmzxJy4I6U_3f1KbvrZFSg8mPKV_pdB7HhodEcskgPTLfsEk3SNMx2sf3IUre1KY1xHM_LmUUuqUZcDozk5WSIhFdrbHi",
)

/**
 * Полная галерея вдохновения пресета (все изображения в сетке).
 */
@Composable
fun InspirationGalleryScreen(
    slug: String,
    onBack: () -> Unit,
    onCreditsClick: () -> Unit = {},
) {
    val viewModel: PresetDetailsViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(slug) { viewModel.load(slug) }

    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    val images = (state.uiState as? UiState.Content)?.data?.galleryImages?.ifEmpty { DEFAULT_GALLERY }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
            NestedTopAppBar(
                title = "Галерея вдохновения",
                onBack = onBack,
                credits = state.credits,
                onCreditsClick = onCreditsClick,
            )

            when (val s = state.uiState) {
                is UiState.Idle,
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(s.message, color = AppColors.StatusError, modifier = Modifier.padding(16.dp))
                    }
                }
                is UiState.Content -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(images.orEmpty()) { index, imageUrl ->
                            AsyncImage(
                                model = imageUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { selectedIndex = index },
                            )
                        }
                    }
                }
            }
        }

        if (images != null) {
            selectedIndex?.let { idx ->
                FullScreenImagePager(
                    images = images,
                    initialIndex = idx,
                    onDismiss = { selectedIndex = null },
                )
            }
        }
    }
}

@Composable
private fun FullScreenImagePager(
    images: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { images.size })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onDismiss() },
    ) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            AsyncImage(
                model = images[page],
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        IconButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).statusBarsPadding(),
        ) {
            Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White)
        }

        Text(
            text = "${pagerState.currentPage + 1} / ${images.size}",
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
        )
    }
}
