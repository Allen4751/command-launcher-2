package com.example.ui.settings

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.heightIn
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwipeDown
import androidx.compose.material.icons.outlined.SwipeUp
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.AppInfo
import com.example.domain.DrawerViewMode
import com.example.domain.IconPackInfo
import com.example.domain.LauncherSettings
import com.example.domain.SwipeDownAction
import com.example.domain.ThemeMode
import com.example.domain.WallpaperRotationInterval
import com.example.domain.WallpaperSource
import com.example.service.AuraAccessibilityService
import com.example.ui.components.SquircleIconImage
import com.example.ui.viewmodel.LauncherUiState

/**
 * Clean iOS-inspired grouped inset Settings screen covering:
 * Appearance, Layout, Gestures, Hidden Apps & Security, and About.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: LauncherUiState,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onBack: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onOpenWallpaperPicker: () -> Unit,
    onSelectIconPack: (String?) -> Unit,
    onSetShowLabels: (Boolean) -> Unit,
    onSetShowBadges: (Boolean) -> Unit,
    onSetPerformanceMode: (Boolean) -> Unit,
    onSetGridSize: (Int, Int) -> Unit,
    onSetDockCount: (Int) -> Unit,
    onSetDrawerViewMode: (DrawerViewMode) -> Unit,
    onSetSwipeDown: (Boolean) -> Unit,
    onSetSwipeDownAction: (SwipeDownAction) -> Unit,
    onSetDoubleTapLock: (Boolean) -> Unit,
    onSetSwipeUp: (Boolean) -> Unit,
    onOpenHiddenApps: () -> Unit,
    onRequestCreatePin: () -> Unit,
    onRequestRemovePin: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onSaveUpdateRepoConfig: (String, String, String) -> Unit,
    onInstallUpdate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val settings = uiState.settings
    var showIconPackSheet by remember { mutableStateOf(false) }
    var showRestrictedNotifDialog by remember { mutableStateOf(false) }

    val activeIconPackLabel = remember(uiState.iconPacks, settings.iconPackPackage) {
        uiState.iconPacks.firstOrNull { it.packageName == settings.iconPackPackage }?.label
            ?: "System Default (Squircle)"
    }
    val accessibilityActive = AuraAccessibilityService.isEnabled

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Quick Setup (prominent "Use as default launcher" & Notification Access)
                item {
                    SettingsSection(title = stringResource(R.string.settings_section_quick_status)) {
                        SettingsClickRow(
                            icon = Icons.Outlined.Home,
                            title = stringResource(R.string.settings_use_as_default),
                            subtitle = if (uiState.isDefaultLauncher) {
                                stringResource(R.string.settings_default_launcher_active)
                            } else {
                                stringResource(R.string.settings_default_launcher_inactive)
                            },
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_HOME_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )
                        SettingsDivider()
                        SettingsClickRow(
                            icon = Icons.Outlined.NotificationsActive,
                            title = stringResource(R.string.settings_notification_access),
                            subtitle = if (uiState.hasNotificationAccess) {
                                stringResource(R.string.settings_notification_access_on)
                            } else {
                                stringResource(R.string.settings_notification_access_off)
                            },
                            onClick = {
                                if (uiState.hasNotificationAccess) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                } else {
                                    showRestrictedNotifDialog = true
                                }
                            }
                        )
                    }
                }

                // 1. Appearance
                item {
                    SettingsSection(title = stringResource(R.string.settings_section_appearance)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_theme),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                            )
                            val modes = listOf(
                                ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                                ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
                                ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system)
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                modes.forEachIndexed { idx, (mode, label) ->
                                    SegmentedButton(
                                        selected = settings.themeMode == mode,
                                        onClick = { onSetThemeMode(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                                        modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                                    ) {
                                        Text(label, maxLines = 1)
                                    }
                                }
                            }
                        }
                        SettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Outlined.ColorLens,
                            title = stringResource(R.string.settings_dynamic_color),
                            subtitle = "Android 12+ Material You palette",
                            checked = settings.dynamicColor,
                            onCheckedChange = onSetDynamicColor
                        )
                        SettingsDivider()
                        WallpaperPreviewRow(
                            settings = settings,
                            onClick = onOpenWallpaperPicker
                        )
                        SettingsDivider()
                        SettingsClickRow(
                            icon = Icons.Outlined.Palette,
                            title = stringResource(R.string.settings_icon_pack),
                            subtitle = activeIconPackLabel,
                            onClick = { showIconPackSheet = true }
                        )
                        SettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Outlined.Apps,
                            title = stringResource(R.string.settings_show_labels),
                            subtitle = "Display app titles under home icons",
                            checked = settings.showIconLabels,
                            onCheckedChange = onSetShowLabels
                        )
                        SettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Outlined.NotificationsActive,
                            title = stringResource(R.string.settings_show_badges),
                            subtitle = "Show unread counts on squircle icons",
                            checked = settings.showNotificationBadges,
                            onCheckedChange = onSetShowBadges
                        )
                        SettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Outlined.Speed,
                            title = stringResource(R.string.settings_performance_mode),
                            subtitle = stringResource(R.string.settings_performance_mode_desc),
                            checked = settings.performanceMode,
                            onCheckedChange = onSetPerformanceMode
                        )
                    }
                }

                // 2. Layout
                item {
                    SettingsSection(title = stringResource(R.string.settings_section_layout)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${stringResource(R.string.settings_grid_columns)} (${settings.gridColumns})",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                listOf(4, 5).forEachIndexed { idx, cols ->
                                    SegmentedButton(
                                        selected = settings.gridColumns == cols,
                                        onClick = { onSetGridSize(cols, settings.gridRows) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, 2)
                                    ) {
                                        Text("$cols columns")
                                    }
                                }
                            }
                        }
                        SettingsDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${stringResource(R.string.settings_grid_rows)} (${settings.gridRows})",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                listOf(5, 6, 7).forEachIndexed { idx, rows ->
                                    SegmentedButton(
                                        selected = settings.gridRows == rows,
                                        onClick = { onSetGridSize(settings.gridColumns, rows) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, 3)
                                    ) {
                                        Text("$rows rows")
                                    }
                                }
                            }
                        }
                        SettingsDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${stringResource(R.string.settings_dock_count)} (${settings.dockCount})",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                listOf(4, 5).forEachIndexed { idx, count ->
                                    SegmentedButton(
                                        selected = settings.dockCount == count,
                                        onClick = { onSetDockCount(count) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, 2)
                                    ) {
                                        Text("$count apps")
                                    }
                                }
                            }
                        }
                        SettingsDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_drawer_view),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                            )
                            val views = listOf(
                                DrawerViewMode.GRID to "Grid",
                                DrawerViewMode.LIST to "A–Z List"
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                views.forEachIndexed { idx, (mode, label) ->
                                    SegmentedButton(
                                        selected = settings.drawerViewMode == mode,
                                        onClick = { onSetDrawerViewMode(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, 2)
                                    ) {
                                        Text(label)
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Gestures
                item {
                    SettingsSection(title = stringResource(R.string.settings_section_gestures)) {
                        SettingsSwitchRow(
                            icon = Icons.Outlined.SwipeDown,
                            title = stringResource(R.string.settings_gesture_swipe_down),
                            subtitle = "Choose Glass Notifications or System Shade",
                            checked = settings.swipeDownNotifications,
                            onCheckedChange = onSetSwipeDown
                        )
                        if (settings.swipeDownNotifications) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 52.dp, end = 16.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val actions = listOf(
                                    SwipeDownAction.GLASS_NOTIFICATIONS to stringResource(R.string.swipe_down_glass),
                                    SwipeDownAction.SYSTEM_SHADE to stringResource(R.string.swipe_down_system)
                                )
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    actions.forEachIndexed { idx, (action, label) ->
                                        SegmentedButton(
                                            selected = settings.swipeDownAction == action,
                                            onClick = { onSetSwipeDownAction(action) },
                                            shape = SegmentedButtonDefaults.itemShape(idx, actions.size)
                                        ) {
                                            Text(label, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                        SettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Outlined.TouchApp,
                            title = stringResource(R.string.settings_gesture_double_tap),
                            subtitle = "Double-tap empty home space to lock",
                            checked = settings.doubleTapLock,
                            onCheckedChange = onSetDoubleTapLock
                        )
                        SettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Outlined.SwipeUp,
                            title = stringResource(R.string.settings_gesture_swipe_up),
                            subtitle = "Open app drawer & universal search",
                            checked = settings.swipeUpDrawer,
                            onCheckedChange = onSetSwipeUp
                        )
                        SettingsDivider()
                        SettingsClickRow(
                            icon = Icons.Outlined.AccessibilityNew,
                            title = stringResource(R.string.settings_open_accessibility),
                            subtitle = if (accessibilityActive) {
                                stringResource(R.string.settings_accessibility_status_on)
                            } else {
                                stringResource(R.string.settings_accessibility_status_off)
                            },
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )
                    }
                }

                // 4. Hidden Apps & Security
                item {
                    SettingsSection(title = stringResource(R.string.settings_section_privacy)) {
                        SettingsClickRow(
                            icon = Icons.Outlined.VisibilityOff,
                            title = stringResource(R.string.settings_hidden_apps),
                            subtitle = "${uiState.hiddenAppInfos.size} hidden",
                            onClick = onOpenHiddenApps
                        )
                        SettingsDivider()
                        SettingsClickRow(
                            icon = Icons.Outlined.Lock,
                            title = stringResource(R.string.settings_app_lock_pin),
                            subtitle = if (settings.hasPinLock) {
                                stringResource(R.string.settings_pin_change)
                            } else {
                                stringResource(R.string.settings_pin_set)
                            },
                            onClick = onRequestCreatePin
                        )
                        if (settings.hasPinLock) {
                            SettingsDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onRequestRemovePin)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_pin_remove),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // 5. Updates (background Git check + ETag delta sync)
                item {
                    SettingsUpdatesSection(
                        config = uiState.updateConfig,
                        status = uiState.updateStatus,
                        onCheckNow = onCheckForUpdates,
                        onToggleAutoCheck = onToggleAutoCheckUpdates,
                        onSaveRepoConfig = onSaveUpdateRepoConfig,
                        onInstallUpdate = onInstallUpdate,
                        downloadPercent = uiState.updateDownloadPercent,
                        installMessage = uiState.updateInstallMessage
                    )
                }

                // 6. About
                item {
                    SettingsSection(title = stringResource(R.string.settings_section_about)) {
                        SettingsClickRow(
                            icon = Icons.Outlined.Home,
                            title = stringResource(R.string.settings_set_default_launcher),
                            subtitle = if (uiState.isDefaultLauncher) {
                                stringResource(R.string.settings_default_launcher_active)
                            } else {
                                stringResource(R.string.settings_default_launcher_inactive)
                            },
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_HOME_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Aura Launcher — ${stringResource(R.string.settings_about_version, com.example.BuildConfig.VERSION_NAME)}",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                                )
                                Text(
                                    text = stringResource(R.string.settings_about_font),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.settings_about_architecture),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showIconPackSheet) {
        IconPackPickerSheet(
            packs = uiState.iconPacks,
            selectedPackage = settings.iconPackPackage,
            onDismiss = { showIconPackSheet = false },
            onSelect = { pkg ->
                onSelectIconPack(pkg)
                showIconPackSheet = false
            }
        )
    }

    if (showRestrictedNotifDialog) {
        AlertDialog(
            onDismissRequest = { showRestrictedNotifDialog = false },
            title = { Text(stringResource(R.string.notif_restricted_title)) },
            text = { Text(stringResource(R.string.notif_restricted_steps)) },
            confirmButton = {
                TextButton(onClick = {
                    showRestrictedNotifDialog = false
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) {
                    Text(stringResource(R.string.notif_step_allow_access))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRestrictedNotifDialog = false
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                }) {
                    Text(stringResource(R.string.notif_step_app_info))
                }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp)
        )
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 52.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    )
}

@Composable
private fun WallpaperPreviewRow(
    settings: LauncherSettings,
    onClick: () -> Unit
) {
    val previewModel: Any? = remember(
        settings.wallpaperSource,
        settings.customWallpaperUri,
        settings.activeRotationUri
    ) {
        when (settings.wallpaperSource) {
            WallpaperSource.BUNDLED_AURORA -> R.drawable.img_wallpaper_aurora
            WallpaperSource.BUNDLED_DUSK -> R.drawable.img_wallpaper_dusk
            WallpaperSource.BUNDLED_MIST -> R.drawable.img_wallpaper_mist
            WallpaperSource.CUSTOM_PHOTO -> settings.customWallpaperUri?.let { Uri.parse(it) }
                ?: R.drawable.img_wallpaper_aurora
            WallpaperSource.ROTATION -> settings.activeRotationUri?.let { Uri.parse(it) }
                ?: R.drawable.img_wallpaper_aurora
            WallpaperSource.SYSTEM_LIVE -> null
        }
    }

    val sourceLabel = when (settings.wallpaperSource) {
        WallpaperSource.BUNDLED_AURORA -> "Aurora"
        WallpaperSource.BUNDLED_DUSK -> "Dusk"
        WallpaperSource.BUNDLED_MIST -> "Mist"
        WallpaperSource.CUSTOM_PHOTO -> "Custom Photo"
        WallpaperSource.ROTATION -> {
            val interval = when (settings.wallpaperRotationInterval) {
                WallpaperRotationInterval.OFF -> stringResource(R.string.wallpaper_rotation_off)
                WallpaperRotationInterval.MINUTES_10 -> stringResource(R.string.wallpaper_rotation_10m)
                WallpaperRotationInterval.MINUTES_30 -> stringResource(R.string.wallpaper_rotation_30m)
                WallpaperRotationInterval.MINUTES_60 -> stringResource(R.string.wallpaper_rotation_60m)
                WallpaperRotationInterval.DAYS_3 -> stringResource(R.string.wallpaper_rotation_3d)
            }
            stringResource(
                R.string.settings_wallpaper_rotation_active,
                interval,
                settings.wallpaperRotationUris.size
            )
        }
        WallpaperSource.SYSTEM_LIVE -> stringResource(R.string.wallpaper_system_live)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("settings_wallpaper_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 42.dp, height = 58.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    width = 0.75.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (previewModel != null) {
                AsyncImage(
                    model = previewModel,
                    contentDescription = "Current wallpaper preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Wallpaper,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_wallpaper),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Blur ${settings.wallpaperBlurDp.toInt()}dp • Dim ${(settings.wallpaperDimAlpha * 100).toInt()}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        ) {
            Text(
                text = stringResource(R.string.settings_wallpaper_customize),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun SettingsClickRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IconPackPickerSheet(
    packs: List<IconPackInfo>,
    selectedPackage: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_icon_pack),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            IconPackRow(
                label = stringResource(R.string.settings_icon_pack_default),
                selected = selectedPackage == null,
                onClick = { onSelect(null) }
            )
            packs.forEach { pack ->
                IconPackRow(
                    label = pack.label,
                    selected = selectedPackage == pack.packageName,
                    onClick = { onSelect(pack.packageName) }
                )
            }
            if (packs.isEmpty()) {
                Text(
                    text = "Install any ADW/Nova/Apex icon pack to theme your squircle icons via appfilter.xml.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp, start = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun IconPackRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenAppsSheet(
    hiddenApps: List<AppInfo>,
    iconPackVersion: Int,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onUnhideApp: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_hidden_apps),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            if (hiddenApps.isEmpty()) {
                Text(
                    text = stringResource(R.string.hidden_apps_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 28.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = minOf(300, LocalConfiguration.current.screenHeightDp * 3 / 5).dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(hiddenApps, key = { it.componentKey }) { app ->
                        val bmp by produceState<Bitmap?>(null, app.componentKey, iconPackVersion) {
                            value = loadIcon(app)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLaunchApp(app) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SquircleIconImage(bitmap = bmp, label = app.label, iconSize = 44.dp)
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(onClick = { onUnhideApp(app.componentKey) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.action_unhide_app))
                            }
                        }
                    }
                }
            }
        }
    }
}
