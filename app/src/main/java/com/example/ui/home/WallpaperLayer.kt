package com.example.ui.home

import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.LauncherSettings
import com.example.domain.WallpaperSource
import com.example.ui.theme.platformBlur

/**
 * Renders the home screen wallpaper with:
 * - Horizontal scroll-linked parallax synced with the home pager
 * - Subtle organic "breathing" scale/drift animation when enabled
 * - Real GPU blur (Android 12+ RenderEffect) and dim scrim controls
 * - Support for bundled Aurora/Dusk/Mist art, custom user photos, or transparent System/Live wallpaper
 */
@Composable
fun WallpaperLayer(
    settings: LauncherSettings,
    scrollFraction: Float,
    extraBlurDp: Float = 0f,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wallpaper_breathing")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 1.04f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_scale"
    )
    val breathDriftY by infiniteTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_drift_y"
    )

    val effectiveScale = if (settings.breathingParallax) breathScale else 1.06f
    val effectiveDriftY = if (settings.breathingParallax) breathDriftY else 0f
    val parallaxTranslationX = -(scrollFraction - 0.5f) * 56f
    val totalBlurDp = (settings.wallpaperBlurDp + extraBlurDp).coerceIn(0f, 36f)

    Box(modifier = modifier.fillMaxSize()) {
        if (settings.wallpaperSource != WallpaperSource.SYSTEM_LIVE) {
            val model: Any = when (settings.wallpaperSource) {
                WallpaperSource.BUNDLED_AURORA -> R.drawable.img_wallpaper_aurora
                WallpaperSource.BUNDLED_DUSK -> R.drawable.img_wallpaper_dusk
                WallpaperSource.BUNDLED_MIST -> R.drawable.img_wallpaper_mist
                WallpaperSource.CUSTOM_PHOTO -> {
                    settings.customWallpaperUri?.let { Uri.parse(it) } ?: R.drawable.img_wallpaper_aurora
                }
                WallpaperSource.SYSTEM_LIVE -> R.drawable.img_wallpaper_aurora
            }
            val previewPainter = if (LocalInspectionMode.current && model is Int) {
                painterResource(model)
            } else {
                null
            }

            AsyncImage(
                model = model,
                contentDescription = "Home screen wallpaper",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = effectiveScale
                        scaleY = effectiveScale
                        translationX = parallaxTranslationX
                        translationY = effectiveDriftY
                    }
                    .platformBlur(totalBlurDp.dp)
            )
        }

        if (settings.wallpaperDimAlpha > 0f || extraBlurDp > 0f) {
            val dim = (settings.wallpaperDimAlpha + (extraBlurDp / 160f)).coerceIn(0f, 0.72f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dim))
            )
        }
    }
}
