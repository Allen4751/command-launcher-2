package com.example.domain

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.runtime.Immutable
import com.squareup.moshi.JsonClass

enum class ThemeMode {
    LIGHT, DARK, SYSTEM
}

enum class DrawerViewMode {
    GRID, LIST
}

enum class SwipeDownAction {
    GLASS_NOTIFICATIONS,
    SYSTEM_SHADE
}

enum class WallpaperSource {
    BUNDLED_AURORA,
    BUNDLED_DUSK,
    BUNDLED_MIST,
    CUSTOM_PHOTO,
    ROTATION,
    SYSTEM_LIVE
}

enum class WallpaperRotationInterval(val durationMillis: Long, val label: String) {
    OFF(0L, "Off"),
    MINUTES_10(10L * 60L * 1000L, "10 min"),
    MINUTES_30(30L * 60L * 1000L, "30 min"),
    MINUTES_60(60L * 60L * 1000L, "60 min"),
    DAYS_3(3L * 24L * 60L * 60L * 1000L, "3 days")
}

@Immutable
@JsonClass(generateAdapter = true)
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
data class LauncherNotification(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val isClearable: Boolean,
    val contentIntent: PendingIntent? = null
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
    val rowSpan: Int,
    /** Order among the page's icons. -1 keeps widgets saved by older versions at the top. */
    val position: Int = -1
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
    val showNotificationBadges: Boolean = true,
    val performanceMode: Boolean = false,
    val drawerViewMode: DrawerViewMode = DrawerViewMode.GRID,
    val iconPackPackage: String? = null,
    val wallpaperSource: WallpaperSource = WallpaperSource.BUNDLED_AURORA,
    val customWallpaperUri: String? = null,
    val wallpaperRotationUris: List<String> = emptyList(),
    val wallpaperRotationInterval: WallpaperRotationInterval = WallpaperRotationInterval.OFF,
    val wallpaperRotationIndex: Int = 0,
    val wallpaperLastRotatedAt: Long = 0L,
    val wallpaperBlurDp: Float = 0f,
    val wallpaperDimAlpha: Float = 0f,
    val breathingParallax: Boolean = false,
    val swipeDownNotifications: Boolean = true,
    val swipeDownAction: SwipeDownAction = SwipeDownAction.GLASS_NOTIFICATIONS,
    val doubleTapLock: Boolean = true,
    val swipeUpDrawer: Boolean = true,
    /** Dock app key to the app that swiping up on its icon opens. */
    val dockSwipeApps: Map<String, String> = emptyMap(),
    val recentAppKeys: List<String> = emptyList(),
    val hiddenApps: Set<String> = emptySet(),
    val pinHash: String? = null,
    val pinSalt: String? = null
) {
    val hasPinLock: Boolean get() = !pinHash.isNullOrBlank() && !pinSalt.isNullOrBlank()
    val activeRotationUri: String?
        get() = if (wallpaperRotationUris.isEmpty()) null
        else wallpaperRotationUris[wallpaperRotationIndex.mod(wallpaperRotationUris.size)]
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
    data class CalculatorResult(
        val expression: String,
        val formattedResult: String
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
