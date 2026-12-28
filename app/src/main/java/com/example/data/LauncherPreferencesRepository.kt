package com.example.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.domain.DrawerViewMode
import com.example.domain.HomeLayoutState
import com.example.domain.LauncherSettings
import com.example.domain.ThemeMode
import com.example.domain.WallpaperSource
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists launcher preferences and home screen layout (pages, dock, folders, widgets)
 * using Jetpack Preferences DataStore + Moshi JSON serialization.
 */
@Singleton
class LauncherPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    moshi: Moshi
) {
    private val layoutAdapter = moshi.adapter(HomeLayoutState::class.java)

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val GRID_ROWS = intPreferencesKey("grid_rows")
        val DOCK_COUNT = intPreferencesKey("dock_count")
        val SHOW_LABELS = booleanPreferencesKey("show_labels")
        val DRAWER_VIEW = stringPreferencesKey("drawer_view_mode")
        val ICON_PACK = stringPreferencesKey("icon_pack_package")
        val WALLPAPER_SOURCE = stringPreferencesKey("wallpaper_source")
        val CUSTOM_WALLPAPER_URI = stringPreferencesKey("custom_wallpaper_uri")
        val WALLPAPER_BLUR = floatPreferencesKey("wallpaper_blur_dp")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim_alpha")
        val BREATHING_PARALLAX = booleanPreferencesKey("breathing_parallax")
        val SWIPE_DOWN_NOTIF = booleanPreferencesKey("swipe_down_notifications")
        val DOUBLE_TAP_LOCK = booleanPreferencesKey("double_tap_lock")
        val SWIPE_UP_DRAWER = booleanPreferencesKey("swipe_up_drawer")
        val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val HOME_LAYOUT_JSON = stringPreferencesKey("home_layout_json")
    }

    val settingsFlow: Flow<LauncherSettings> = dataStore.data.map { prefs ->
        LauncherSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.LIGHT,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            gridColumns = (prefs[Keys.GRID_COLUMNS] ?: 4).coerceIn(4, 5),
            gridRows = (prefs[Keys.GRID_ROWS] ?: 6).coerceIn(5, 7),
            dockCount = (prefs[Keys.DOCK_COUNT] ?: 4).coerceIn(4, 5),
            showIconLabels = prefs[Keys.SHOW_LABELS] ?: true,
            drawerViewMode = prefs[Keys.DRAWER_VIEW]?.let {
                runCatching { DrawerViewMode.valueOf(it) }.getOrNull()
            } ?: DrawerViewMode.GRID,
            iconPackPackage = prefs[Keys.ICON_PACK]?.takeIf { it.isNotBlank() },
            wallpaperSource = prefs[Keys.WALLPAPER_SOURCE]?.let {
                runCatching { WallpaperSource.valueOf(it) }.getOrNull()
            } ?: WallpaperSource.BUNDLED_AURORA,
            customWallpaperUri = prefs[Keys.CUSTOM_WALLPAPER_URI]?.takeIf { it.isNotBlank() },
            wallpaperBlurDp = (prefs[Keys.WALLPAPER_BLUR] ?: 0f).coerceIn(0f, 30f),
            wallpaperDimAlpha = (prefs[Keys.WALLPAPER_DIM] ?: 0f).coerceIn(0f, 0.7f),
            breathingParallax = prefs[Keys.BREATHING_PARALLAX] ?: true,
            swipeDownNotifications = prefs[Keys.SWIPE_DOWN_NOTIF] ?: true,
            doubleTapLock = prefs[Keys.DOUBLE_TAP_LOCK] ?: true,
            swipeUpDrawer = prefs[Keys.SWIPE_UP_DRAWER] ?: true,
            hiddenApps = prefs[Keys.HIDDEN_APPS] ?: emptySet(),
            pinHash = prefs[Keys.PIN_HASH],
            pinSalt = prefs[Keys.PIN_SALT]
        )
    }

    val homeLayoutFlow: Flow<HomeLayoutState> = dataStore.data.map { prefs ->
        val json = prefs[Keys.HOME_LAYOUT_JSON]
        if (json.isNullOrBlank()) {
            HomeLayoutState()
        } else {
            runCatching { layoutAdapter.fromJson(json) }.getOrNull() ?: HomeLayoutState()
        }
    }

    suspend fun saveHomeLayout(layout: HomeLayoutState) {
        dataStore.edit { prefs ->
            prefs[Keys.HOME_LAYOUT_JSON] = layoutAdapter.toJson(layout)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setGridSize(columns: Int, rows: Int) {
        dataStore.edit {
            it[Keys.GRID_COLUMNS] = columns.coerceIn(4, 5)
            it[Keys.GRID_ROWS] = rows.coerceIn(5, 7)
        }
    }

    suspend fun setDockCount(count: Int) {
        dataStore.edit { it[Keys.DOCK_COUNT] = count.coerceIn(4, 5) }
    }

    suspend fun setShowIconLabels(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_LABELS] = show }
    }

    suspend fun setDrawerViewMode(mode: DrawerViewMode) {
        dataStore.edit { it[Keys.DRAWER_VIEW] = mode.name }
    }

    suspend fun setIconPack(packageName: String?) {
        dataStore.edit {
            if (packageName.isNullOrBlank()) {
                it.remove(Keys.ICON_PACK)
            } else {
                it[Keys.ICON_PACK] = packageName
            }
        }
    }

    suspend fun setWallpaper(source: WallpaperSource, customUri: String? = null) {
        dataStore.edit {
            it[Keys.WALLPAPER_SOURCE] = source.name
            if (customUri != null) {
                it[Keys.CUSTOM_WALLPAPER_URI] = customUri
            } else if (source != WallpaperSource.CUSTOM_PHOTO) {
                it.remove(Keys.CUSTOM_WALLPAPER_URI)
            }
        }
    }

    suspend fun setWallpaperBlur(blurDp: Float) {
        dataStore.edit { it[Keys.WALLPAPER_BLUR] = blurDp.coerceIn(0f, 30f) }
    }

    suspend fun setWallpaperDim(dimAlpha: Float) {
        dataStore.edit { it[Keys.WALLPAPER_DIM] = dimAlpha.coerceIn(0f, 0.7f) }
    }

    suspend fun setBreathingParallax(enabled: Boolean) {
        dataStore.edit { it[Keys.BREATHING_PARALLAX] = enabled }
    }

    suspend fun setSwipeDownNotifications(enabled: Boolean) {
        dataStore.edit { it[Keys.SWIPE_DOWN_NOTIF] = enabled }
    }

    suspend fun setDoubleTapLock(enabled: Boolean) {
        dataStore.edit { it[Keys.DOUBLE_TAP_LOCK] = enabled }
    }

    suspend fun setSwipeUpDrawer(enabled: Boolean) {
        dataStore.edit { it[Keys.SWIPE_UP_DRAWER] = enabled }
    }

    suspend fun toggleHiddenApp(componentKey: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_APPS] ?: emptySet()
            prefs[Keys.HIDDEN_APPS] = if (componentKey in current) {
                current - componentKey
            } else {
                current + componentKey
            }
        }
    }

    suspend fun setHiddenApp(componentKey: String, hidden: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_APPS] ?: emptySet()
            prefs[Keys.HIDDEN_APPS] = if (hidden) current + componentKey else current - componentKey
        }
    }

    suspend fun setPin(hash: String?, salt: String?) {
        dataStore.edit { prefs ->
            if (hash.isNullOrBlank() || salt.isNullOrBlank()) {
                prefs.remove(Keys.PIN_HASH)
                prefs.remove(Keys.PIN_SALT)
            } else {
                prefs[Keys.PIN_HASH] = hash
                prefs[Keys.PIN_SALT] = salt
            }
        }
    }
}
