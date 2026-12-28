package com.example.ui.home

import com.example.ui.theme.minimumWallpaperDim
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.MaterialTheme
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import kotlin.math.roundToInt

/**
 * Renders the home screen wallpaper with zero-recomposition layer-phase motion:
 * - Crossfade transitions for gallery rotation slideshows (10m / 30m / 60m / 3d)
 * - Horizontal scroll-linked parallax read inside [graphicsLayer] (never recomposes root on swipe)
 * - Subtle organic "breathing" drift ONLY allocated when active (stopped in Performance Mode / overlays)
 * - Smoothly animated real GPU blur (Android 12+ RenderEffect, rounded to 2dp steps for efficiency)
 *   so pulling down Control Center or opening overlays blurs the wallpaper in place just like iOS
 */
@Composable
fun WallpaperLayer(
    settings: LauncherSettings,
    scrollFractionProvider: () -> Float,
    extraBlurDp: Float = 0f,
    isOverlayActive: Boolean = false,
    previewBlurDp: Float? = null,
    previewDimAlpha: Float? = null,
    modifier: Modifier = Modifier
) {
    val shouldBreathe = settings.breathingParallax && !settings.performanceMode && !isOverlayActive
    val breathScaleState: State<Float>?
    val breathDriftYState: State<Float>?
    if (shouldBreathe) {
        val infiniteTransition = rememberInfiniteTransition(label = "wallpaper_breathing")
        breathScaleState = infiniteTransition.animateFloat(
            initialValue = 1.04f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "breath_scale"
        )
        breathDriftYState = infiniteTransition.animateFloat(
            initialValue = -8f,
            targetValue = 8f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 20000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "breath_drift_y"
        )
    } else {
        breathScaleState = null
        breathDriftYState = null
    }

    val latestScrollProvider = rememberUpdatedState(scrollFractionProvider)
    val baseBlur = previewBlurDp ?: if (settings.performanceMode) 0f else settings.wallpaperBlurDp
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val baseDim = maxOf(
        previewDimAlpha ?: settings.wallpaperDimAlpha,
        minimumWallpaperDim(settings.wallpaperSource, darkTheme)
    )
    val targetBlurDp = (baseBlur + extraBlurDp).coerceIn(0f, 34f)
    val animatedBlur by animateFloatAsState(
        targetValue = targetBlurDp,
        animationSpec = snap(),
        label = "wallpaper_overlay_blur"
    )
    // Quantize to 2dp steps to avoid churning GPU RenderEffect allocations mid-animation
    val steppedBlurDp = ((animatedBlur / 2f).roundToInt() * 2).toFloat()

    val model: Any? = when (settings.wallpaperSource) {
        WallpaperSource.BUNDLED_AURORA -> R.drawable.img_wallpaper_aurora
        WallpaperSource.BUNDLED_DUSK -> R.drawable.img_wallpaper_dusk
        WallpaperSource.BUNDLED_MIST -> R.drawable.img_wallpaper_mist
        WallpaperSource.CUSTOM_PHOTO -> {
            settings.customWallpaperUri?.let { Uri.parse(it) } ?: R.drawable.img_wallpaper_aurora
        }
        WallpaperSource.ROTATION -> {
            settings.activeRotationUri?.let { Uri.parse(it) } ?: R.drawable.img_wallpaper_aurora
        }
        WallpaperSource.SYSTEM_LIVE -> null
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (model != null) {
            Crossfade(
                targetState = model,
                animationSpec = tween(durationMillis = 600),
                label = "wallpaper_crossfade"
            ) { currentModel ->
                val previewPainter = if (LocalInspectionMode.current && currentModel is Int) {
                    painterResource(currentModel)
                } else {
                    null
                }
                AsyncImage(
                    model = currentModel,
                    contentDescription = "Home screen wallpaper",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val scale = breathScaleState?.value ?: 1.05f
                            val driftY = breathDriftYState?.value ?: 0f
                            val parallaxX = if (settings.performanceMode) {
                                0f
                            } else {
                                -(latestScrollProvider.value() - 0.5f) * 48f
                            }
                            scaleX = scale
                            scaleY = scale
                            translationX = parallaxX
                            translationY = driftY
                        }
                        .platformBlur(steppedBlurDp.dp)
                )
            }
        }

        if (baseDim > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = baseDim.coerceIn(0f, 0.72f)))
            )
        }
    }
}
