package com.app.presentation.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import com.app.presentation.theme.AppColors
import kotlin.math.roundToInt

/** Used only until the "before" photo's real dimensions are known (first composition / load failure). */
private const val FALLBACK_ASPECT_RATIO = 0.9f

@Composable
fun ComparisonSlider(
    beforeUrl: String,
    afterUrl: String,
    modifier: Modifier = Modifier
) {
    var sliderPosition by remember { mutableFloatStateOf(0.5f) }

    // The room photo the user actually uploaded is what should never be cropped - shape the whole
    // slider to its real aspect ratio (instead of a fixed guess) so it always displays in full;
    // the AI result, whatever aspect ratio it came back in, is Crop-fit into that same shape below.
    val beforePainter = rememberAsyncImagePainter(beforeUrl)
    val beforeIntrinsicSize = beforePainter.intrinsicSize
    val aspectRatio = if (beforeIntrinsicSize.isSpecified && beforeIntrinsicSize.height > 0f) {
        beforeIntrinsicSize.width / beforeIntrinsicSize.height
    } else {
        FALLBACK_ASPECT_RATIO
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { _, dragAmount ->
                    val width = size.width
                    if (width > 0) {
                        sliderPosition = (sliderPosition + dragAmount / width).coerceIn(0f, 1f)
                    }
                }
            }
    ) {
        val widthPx = constraints.maxWidth
        val heightPx = constraints.maxHeight

        Image(
            painter = beforePainter,
            contentDescription = "До",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        AsyncImage(
            model = afterUrl,
            contentDescription = "После",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(object : Shape {
                    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                        return Outline.Rectangle(
                            Rect(
                                left = size.width * sliderPosition,
                                top = 0f,
                                right = size.width,
                                bottom = size.height
                            )
                        )
                    }
                })
        )

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxSize()
                    .offset { IntOffset((widthPx * sliderPosition).roundToInt() - 1.dp.roundToPx(), 0) }
                    .background(AppColors.AccentPrimary)
            )

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .offset {
                        IntOffset(
                            (widthPx * sliderPosition).roundToInt() - 18.dp.roundToPx(),
                            (heightPx / 2f).roundToInt() - 18.dp.roundToPx()
                        )
                    }
                    .clip(CircleShape)
                    .background(AppColors.AccentPrimary)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(modifier = Modifier.width(2.dp).height(14.dp).background(Color.White))
                    Box(modifier = Modifier.width(2.dp).height(14.dp).background(Color.White))
                }
            }
        }
    }
}
