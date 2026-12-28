package com.example.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Applies a real GPU-accelerated blur on Android 12+ (API 31+) via [RenderEffect].
 * Caches the [RenderEffect] instance per pixel radius to eliminate per-frame allocations.
 * Gracefully becomes a no-op on Android 11 (API 30).
 */
fun Modifier.platformBlur(radius: Dp): Modifier = composed {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.dp) {
        val radiusPx = with(LocalDensity.current) { radius.toPx() }
        val cachedEffect = remember(radiusPx) {
            RenderEffect
                .createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        }
        graphicsLayer {
            renderEffect = cachedEffect
        }
    } else {
        this
    }
}

/**
 * Signature frosted-glass surface modifier with:
 * - Soft layered ambient shadow
 * - Translucent surface fill tuned for light/dark readability
 * - Delicate vertical sheen gradient (brighter top edge like real glass)
 * - Crisp hairline highlight border
 */
fun Modifier.frostedGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    fillColor: Color,
    borderColor: Color,
    elevation: Dp = 10.dp,
    borderWidth: Dp = 0.75.dp,
    sheenAlpha: Float = 0.14f
): Modifier = composed {
    val sheenBrush = remember(sheenAlpha) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = sheenAlpha),
                Color.White.copy(alpha = sheenAlpha * 0.25f),
                Color.Transparent
            )
        )
    }
    this
        .shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.14f),
            spotColor = Color.Black.copy(alpha = 0.10f)
        )
        .clip(shape)
        .background(fillColor)
        .background(sheenBrush)
        .border(width = borderWidth, color = borderColor, shape = shape)
}
