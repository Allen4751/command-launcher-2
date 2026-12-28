package com.example.ui.theme

import com.example.domain.WallpaperSource

/** Extra dim so light wallpapers don't glare (or swallow white text) in dark theme. */
fun minimumWallpaperDim(source: WallpaperSource, darkTheme: Boolean): Float = when {
    !darkTheme -> 0f
    source == WallpaperSource.BUNDLED_AURORA || source == WallpaperSource.BUNDLED_MIST -> 0.45f
    source == WallpaperSource.BUNDLED_DUSK -> 0f
    else -> 0.25f
}

/** Whether text drawn straight on the wallpaper should be white. */
fun usesLightWallpaperText(source: WallpaperSource, darkTheme: Boolean, dim: Float): Boolean =
    darkTheme || dim > 0.35f ||
        (source != WallpaperSource.BUNDLED_AURORA && source != WallpaperSource.BUNDLED_MIST)
