package com.example.data

import kotlinx.coroutines.flow.first
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.domain.DrawerViewMode
import com.example.domain.HomeLayoutState
import com.example.domain.LauncherSettings
import com.example.domain.SwipeDownAction
import com.example.domain.ThemeMode
import com.example.domain.UpdateCheckConfig
import com.example.domain.WallpaperRotationInterval
import com.example.domain.WallpaperSource
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists launcher preferences, wallpaper rotation schedule, recents, and home layout
 * using Jetpack Preferences DataStore + Moshi JSON serialization.
 */
@Singleton
class LauncherPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    moshi: Moshi
) {
    private val layoutAdapter = moshi.adapter(HomeLayoutState::class.java)
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val GRID_ROWS = intPreferencesKey("grid_rows")
        val DOCK_COUNT = intPreferencesKey("dock_count")
        val SHOW_LABELS = booleanPreferencesKey("show_labels")
        val SHOW_BADGES = booleanPreferencesKey("show_notification_badges")
        val PERFORMANCE_MODE = booleanPreferencesKey("performance_mode")
        val DRAWER_VIEW = stringPreferencesKey("drawer_view_mode")
        val ICON_PACK = stringPreferencesKey("icon_pack_package")
        val WALLPAPER_SOURCE = stringPreferencesKey("wallpaper_source")
        val CUSTOM_WALLPAPER_URI = stringPreferencesKey("custom_wallpaper_uri")
        val ROTATION_URIS_JSON = stringPreferencesKey("wallpaper_rotation_uris_json")
        val ROTATION_INTERVAL = stringPreferencesKey("wallpaper_rotation_interval")
        val ROTATION_INDEX = intPreferencesKey("wallpaper_rotation_index")
        val ROTATION_LAST_AT = longPreferencesKey("wallpaper_last_rotated_at")
        val WALLPAPER_BLUR = floatPreferencesKey("wallpaper_blur_dp")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim_alpha")
        val BREATHING_PARALLAX = booleanPreferencesKey("breathing_parallax")
        val SWIPE_DOWN_NOTIF = booleanPreferencesKey("swipe_down_notifications")
        val SWIPE_DOWN_ACTION = stringPreferencesKey("swipe_down_action")
        val DOUBLE_TAP_LOCK = booleanPreferencesKey("double_tap_lock")
        val SWIPE_UP_DRAWER = booleanPreferencesKey("swipe_up_drawer")
        val RECENT_APPS_JSON = stringPreferencesKey("recent_apps_json")
        val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val HOME_LAYOUT_JSON = stringPreferencesKey("home_layout_json")
        val KNOWN_APPS = stringSetPreferencesKey("known_apps")
        val DOCK_SWIPE_APPS = stringSetPreferencesKey("dock_swipe_apps")
        val UPDATE_REPO_OWNER = stringPreferencesKey("update_repo_owner")
        val UPDATE_REPO_NAME = stringPreferencesKey("update_repo_name")
        val UPDATE_BRANCH = stringPreferencesKey("update_branch")
        val UPDATE_AUTO_CHECK = booleanPreferencesKey("update_auto_check")
        val UPDATE_INTERVAL_HOURS = intPreferencesKey("update_interval_hours")
        val UPDATE_LAST_CHECKED = longPreferencesKey("update_last_checked")
        val UPDATE_LAST_ETAG = stringPreferencesKey("update_last_etag")
        val UPDATE_CONTENT_REV = intPreferencesKey("update_content_revision")
    }

    val settingsFlow: Flow<LauncherSettings> = dataStore.data.map { prefs ->
        val rotationUris = prefs[Keys.ROTATION_URIS_JSON]?.let { json ->
            runCatching { stringListAdapter.fromJson(json) }.getOrNull()
        } ?: emptyList()
        val recentApps = prefs[Keys.RECENT_APPS_JSON]?.let { json ->
            runCatching { stringListAdapter.fromJson(json) }.getOrNull()
        } ?: emptyList()

        LauncherSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.LIGHT,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            gridColumns = (prefs[Keys.GRID_COLUMNS] ?: 4).coerceIn(4, 5),
            gridRows = (prefs[Keys.GRID_ROWS] ?: 6).coerceIn(5, 7),
            dockCount = (prefs[Keys.DOCK_COUNT] ?: 4).coerceIn(4, 5),
            showIconLabels = prefs[Keys.SHOW_LABELS] ?: true,
            showNotificationBadges = prefs[Keys.SHOW_BADGES] ?: true,
            performanceMode = prefs[Keys.PERFORMANCE_MODE] ?: false,
            drawerViewMode = prefs[Keys.DRAWER_VIEW]?.let {
                runCatching { DrawerViewMode.valueOf(it) }.getOrNull()
            } ?: DrawerViewMode.GRID,
            iconPackPackage = prefs[Keys.ICON_PACK]?.takeIf { it.isNotBlank() },
            wallpaperSource = prefs[Keys.WALLPAPER_SOURCE]?.let {
                runCatching { WallpaperSource.valueOf(it) }.getOrNull()
            } ?: WallpaperSource.BUNDLED_AURORA,
            customWallpaperUri = prefs[Keys.CUSTOM_WALLPAPER_URI]?.takeIf { it.isNotBlank() },
            wallpaperRotationUris = rotationUris,
            wallpaperRotationInterval = prefs[Keys.ROTATION_INTERVAL]?.let {
                runCatching { WallpaperRotationInterval.valueOf(it) }.getOrNull()
            } ?: WallpaperRotationInterval.OFF,
            wallpaperRotationIndex = prefs[Keys.ROTATION_INDEX] ?: 0,
            wallpaperLastRotatedAt = prefs[Keys.ROTATION_LAST_AT] ?: 0L,
            wallpaperBlurDp = (prefs[Keys.WALLPAPER_BLUR] ?: 0f).coerceIn(0f, 30f),
            wallpaperDimAlpha = (prefs[Keys.WALLPAPER_DIM] ?: 0f).coerceIn(0f, 0.7f),
            breathingParallax = prefs[Keys.BREATHING_PARALLAX] ?: false,
            swipeDownNotifications = prefs[Keys.SWIPE_DOWN_NOTIF] ?: true,
            swipeDownAction = prefs[Keys.SWIPE_DOWN_ACTION]?.let {
                runCatching { SwipeDownAction.valueOf(it) }.getOrNull()
            } ?: SwipeDownAction.GLASS_NOTIFICATIONS,
            doubleTapLock = prefs[Keys.DOUBLE_TAP_LOCK] ?: true,
            swipeUpDrawer = prefs[Keys.SWIPE_UP_DRAWER] ?: true,
            recentAppKeys = recentApps,
            dockSwipeApps = prefs[Keys.DOCK_SWIPE_APPS].orEmpty()
                .associate { it.substringBefore('\n') to it.substringAfter('\n') },
            hiddenApps = prefs[Keys.HIDDEN_APPS] ?: emptySet(),
            pinHash = prefs[Keys.PIN_HASH],
            pinSalt = prefs[Keys.PIN_SALT]
        )
    }.distinctUntilChanged()

    val homeLayoutFlow: Flow<HomeLayoutState> = dataStore.data
        .map { it[Keys.HOME_LAYOUT_JSON].orEmpty() }
        .distinctUntilChanged()
        .map { json ->
            if (json.isBlank()) {
                HomeLayoutState()
            } else {
                runCatching { layoutAdapter.fromJson(json) }.getOrNull() ?: HomeLayoutState()
            }
        }

    val updateConfigFlow: Flow<UpdateCheckConfig> = dataStore.data.map { prefs ->
        UpdateCheckConfig(
            repoOwner = prefs[Keys.UPDATE_REPO_OWNER]?.takeIf { it.isNotBlank() } ?: "Allen4751",
            repoName = prefs[Keys.UPDATE_REPO_NAME]?.takeIf { it.isNotBlank() } ?: "command-launcher-2",
            branch = prefs[Keys.UPDATE_BRANCH]?.takeIf { it.isNotBlank() } ?: "main",
            autoCheckEnabled = prefs[Keys.UPDATE_AUTO_CHECK] ?: true,
            checkIntervalHours = (prefs[Keys.UPDATE_INTERVAL_HOURS] ?: 12).coerceIn(1, 72),
            lastCheckedAtMillis = prefs[Keys.UPDATE_LAST_CHECKED] ?: 0L,
            lastETag = prefs[Keys.UPDATE_LAST_ETAG],
            cachedContentRevision = prefs[Keys.UPDATE_CONTENT_REV] ?: 1
        )
    }.distinctUntilChanged()

    suspend fun saveUpdateRepoConfig(owner: String, repo: String, branch: String) {
        dataStore.edit { prefs ->
            prefs[Keys.UPDATE_REPO_OWNER] = owner.trim()
            prefs[Keys.UPDATE_REPO_NAME] = repo.trim()
            prefs[Keys.UPDATE_BRANCH] = branch.trim().ifBlank { "main" }
            prefs.remove(Keys.UPDATE_LAST_ETAG)
        }
    }

    suspend fun setUpdateAutoCheck(enabled: Boolean, intervalHours: Int? = null) {
        dataStore.edit { prefs ->
            prefs[Keys.UPDATE_AUTO_CHECK] = enabled
            if (intervalHours != null) {
                prefs[Keys.UPDATE_INTERVAL_HOURS] = intervalHours.coerceIn(1, 72)
            }
        }
    }

    suspend fun recordUpdateCheck(checkedAtMillis: Long, etag: String?, contentRevision: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.UPDATE_LAST_CHECKED] = checkedAtMillis
            if (!etag.isNullOrBlank()) {
                prefs[Keys.UPDATE_LAST_ETAG] = etag
            }
            prefs[Keys.UPDATE_CONTENT_REV] = contentRevision
        }
    }

    suspend fun knownApps(): Set<String> = dataStore.data.first()[Keys.KNOWN_APPS].orEmpty()

    suspend fun saveKnownApps(keys: Set<String>) {
        dataStore.edit { it[Keys.KNOWN_APPS] = keys }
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

    suspend fun setShowNotificationBadges(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_BADGES] = show }
    }

    suspend fun setPerformanceMode(enabled: Boolean) {
        dataStore.edit { it[Keys.PERFORMANCE_MODE] = enabled }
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

    suspend fun updateRotationGallery(uris: List<String>, switchToRotation: Boolean = true) {
        dataStore.edit { prefs ->
            prefs[Keys.ROTATION_URIS_JSON] = stringListAdapter.toJson(uris.distinct().take(20))
            if (uris.isEmpty()) {
                prefs[Keys.ROTATION_INDEX] = 0
                if (prefs[Keys.WALLPAPER_SOURCE] == WallpaperSource.ROTATION.name) {
                    prefs[Keys.WALLPAPER_SOURCE] = WallpaperSource.BUNDLED_AURORA.name
                }
            } else if (switchToRotation) {
                prefs[Keys.WALLPAPER_SOURCE] = WallpaperSource.ROTATION.name
                if ((prefs[Keys.ROTATION_LAST_AT] ?: 0L) == 0L) {
                    prefs[Keys.ROTATION_LAST_AT] = System.currentTimeMillis()
                }
            }
        }
    }

    suspend fun setWallpaperRotationInterval(interval: WallpaperRotationInterval) {
        dataStore.edit { prefs ->
            prefs[Keys.ROTATION_INTERVAL] = interval.name
            if (interval != WallpaperRotationInterval.OFF) {
                prefs[Keys.ROTATION_LAST_AT] = System.currentTimeMillis()
                val existingJson = prefs[Keys.ROTATION_URIS_JSON]
                val hasUris = existingJson?.let {
                    runCatching { stringListAdapter.fromJson(it) }.getOrNull()?.isNotEmpty()
                } ?: false
                if (hasUris) {
                    prefs[Keys.WALLPAPER_SOURCE] = WallpaperSource.ROTATION.name
                }
            }
        }
    }

    suspend fun setWallpaperRotationState(index: Int, timestampMillis: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.ROTATION_INDEX] = index
            prefs[Keys.ROTATION_LAST_AT] = timestampMillis
            prefs[Keys.WALLPAPER_SOURCE] = WallpaperSource.ROTATION.name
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

    suspend fun setSwipeDownAction(action: SwipeDownAction) {
        dataStore.edit { it[Keys.SWIPE_DOWN_ACTION] = action.name }
    }

    suspend fun setDoubleTapLock(enabled: Boolean) {
        dataStore.edit { it[Keys.DOUBLE_TAP_LOCK] = enabled }
    }

    /** Sets or, with a null [appKey], clears what swiping up on a dock icon opens. */
    suspend fun setDockSwipeApp(dockKey: String, appKey: String?) {
        dataStore.edit { prefs ->
            val others = prefs[Keys.DOCK_SWIPE_APPS].orEmpty().filterNot { it.substringBefore('\n') == dockKey }.toSet()
            prefs[Keys.DOCK_SWIPE_APPS] = if (appKey == null) others else others + "$dockKey\n$appKey"
        }
    }

    suspend fun setSwipeUpDrawer(enabled: Boolean) {
        dataStore.edit { it[Keys.SWIPE_UP_DRAWER] = enabled }
    }

    suspend fun recordRecentApp(componentKey: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_APPS_JSON]?.let {
                runCatching { stringListAdapter.fromJson(it) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(componentKey) + current.filterNot { it == componentKey }).take(5)
            prefs[Keys.RECENT_APPS_JSON] = stringListAdapter.toJson(updated)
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
