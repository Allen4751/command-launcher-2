package com.example.domain

import android.content.Intent
import androidx.compose.runtime.Immutable
import com.squareup.moshi.JsonClass

enum class ThemeMode {
    LIGHT, DARK, SYSTEM
}

enum class DrawerViewMode {
    GRID, LIST
}

enum class WallpaperSource {
    BUNDLED_AURORA,
    BUNDLED_DUSK,
    BUNDLED_MIST,
    CUSTOM_PHOTO,
    SYSTEM_LIVE
}

@Immutable
data class AppInfo(
    val componentKey: String,
    val packageName: String,
    val activityName: String,
    val label: String,
    val isSystemApp: Boolean = false
) {
    val firstIndexChar: Char
        get() {
            val ch = label.trim().firstOrNull()?.uppercaseChar() ?: '#'
            return if (ch in 'A'..'Z') ch else '#'
        }
}

@Immutable
data class IconPackInfo(
    val packageName: String,
    val label: String
)

@Immutable
@JsonClass(generateAdapter = true)
data class FolderData(
    val id: String,
    val name: String,
    val page: Int,
    val position: Int,
    val appKeys: List<String>
)

@Immutable
@JsonClass(generateAdapter = true)
data class WidgetData(
    val id: String,
    val appWidgetId: Int,
    val providerPackage: String,
    val providerClass: String,
    val label: String,
    val page: Int,
    val colSpan: Int,
    val rowSpan: Int
)

@Immutable
@JsonClass(generateAdapter = true)
data class HomeAppSlot(
    val componentKey: String,
    val page: Int,
    val position: Int
)

@Immutable
@JsonClass(generateAdapter = true)
data class HomeLayoutState(
    val initialized: Boolean = false,
    val pageCount: Int = 2,
    val homeApps: List<HomeAppSlot> = emptyList(),
    val dockApps: List<String> = emptyList(),
    val folders: List<FolderData> = emptyList(),
    val widgets: List<WidgetData> = emptyList()
)

@Immutable
data class LauncherSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val dynamicColor: Boolean = false,
    val gridColumns: Int = 4,
    val gridRows: Int = 6,
    val dockCount: Int = 4,
    val showIconLabels: Boolean = true,
    val drawerViewMode: DrawerViewMode = DrawerViewMode.GRID,
    val iconPackPackage: String? = null,
    val wallpaperSource: WallpaperSource = WallpaperSource.BUNDLED_AURORA,
    val customWallpaperUri: String? = null,
    val wallpaperBlurDp: Float = 0f,
    val wallpaperDimAlpha: Float = 0f,
    val breathingParallax: Boolean = true,
    val swipeDownNotifications: Boolean = true,
    val doubleTapLock: Boolean = true,
    val swipeUpDrawer: Boolean = true,
    val hiddenApps: Set<String> = emptySet(),
    val pinHash: String? = null,
    val pinSalt: String? = null
) {
    val hasPinLock: Boolean get() = !pinHash.isNullOrBlank() && !pinSalt.isNullOrBlank()
}

sealed interface SearchItem {
    @Immutable
    data class ContactItem(
        val id: Long,
        val displayName: String,
        val lookupKey: String,
        val phoneNumber: String?
    ) : SearchItem

    @Immutable
    data class SettingShortcut(
        val id: String,
        val title: String,
        val subtitle: String,
        val keywords: List<String>,
        val intentAction: String
    ) : SearchItem

    @Immutable
    data class WebQuery(
        val query: String,
        val searchIntent: Intent? = null
    ) : SearchItem
}

@Immutable
data class WidgetProviderOption(
    val providerPackage: String,
    val providerClass: String,
    val label: String,
    val appName: String,
    val minWidthDp: Int,
    val minHeightDp: Int,
    val defaultColSpan: Int,
    val defaultRowSpan: Int
)

enum class AppScreen {
    HOME,
    SETTINGS
}
