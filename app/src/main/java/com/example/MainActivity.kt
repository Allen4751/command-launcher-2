package com.example

import android.Manifest
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AppInfo
import com.example.domain.AppScreen
import com.example.domain.ThemeMode
import com.example.domain.WidgetData
import com.example.domain.WidgetProviderOption
import com.example.ui.drawer.AppDrawerSheet
import com.example.ui.home.AppContextMenuOverlay
import com.example.ui.home.EmptySpaceActionsSheet
import com.example.ui.home.FolderOverlay
import com.example.ui.home.HomeScreen
import com.example.ui.home.WallpaperLayer
import com.example.ui.settings.HiddenAppsSheet
import com.example.ui.settings.PinDialogMode
import com.example.ui.settings.PinLockDialog
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.WallpaperPickerSheet
import com.example.ui.settings.WidgetPickerSheet
import com.example.ui.theme.AuraLauncherTheme
import com.example.ui.viewmodel.LauncherViewModel
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID

private const val AURA_APPWIDGET_HOST_ID = 2048

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()
    private lateinit var appWidgetHost: AppWidgetHost
    private lateinit var appWidgetManager: AppWidgetManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appWidgetManager = AppWidgetManager.getInstance(this)
        appWidgetHost = AppWidgetHost(this, AURA_APPWIDGET_HOST_ID)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isDark = when (uiState.settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            // Sync status bar & navigation bar icon contrast with active light/dark theme
            DisposableEffect(isDark) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
                onDispose {}
            }

            AuraLauncherTheme(
                themeMode = uiState.settings.themeMode,
                dynamicColor = uiState.settings.dynamicColor
            ) {
                AuraLauncherRoot(
                    viewModel = viewModel,
                    appWidgetHost = appWidgetHost,
                    appWidgetManager = appWidgetManager
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { appWidgetHost.startListening() }
        viewModel.refreshApps()
    }

    override fun onStop() {
        runCatching { appWidgetHost.stopListening() }
        super.onStop()
    }
}

@Composable
private fun AuraLauncherRoot(
    viewModel: LauncherViewModel,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }
    var isDrawerOpen by remember { mutableStateOf(false) }
    var isEditingLayout by remember { mutableStateOf(false) }
    var openedFolderId by remember { mutableStateOf<String?>(null) }
    var contextMenuApp by remember { mutableStateOf<AppInfo?>(null) }
    var showEmptySpaceSheet by remember { mutableStateOf(false) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    var showWidgetPicker by remember { mutableStateOf(false) }
    var showHiddenAppsSheet by remember { mutableStateOf(false) }
    var showAccessibilityPrompt by remember { mutableStateOf(false) }
    var pinDialogState by remember { mutableStateOf<Pair<PinDialogMode, () -> Unit>?>(null) }
    var pagerScrollFraction by remember { mutableFloatStateOf(0.5f) }

    // Pending widget bind info for ACTION_APPWIDGET_BIND flow
    var pendingWidgetOption by remember { mutableStateOf<WidgetProviderOption?>(null) }
    var pendingAppWidgetId by remember { mutableStateOf(AppWidgetManager.INVALID_APPWIDGET_ID) }

    val bindWidgetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val option = pendingWidgetOption
        val id = pendingAppWidgetId
        if (result.resultCode == android.app.Activity.RESULT_OK && option != null &&
            id != AppWidgetManager.INVALID_APPWIDGET_ID
        ) {
            viewModel.addWidget(
                WidgetData(
                    id = UUID.randomUUID().toString(),
                    appWidgetId = id,
                    providerPackage = option.providerPackage,
                    providerClass = option.providerClass,
                    label = option.label,
                    page = 0,
                    colSpan = option.defaultColSpan,
                    rowSpan = option.defaultRowSpan
                )
            )
        } else if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            runCatching { appWidgetHost.deleteAppWidgetId(id) }
        }
        pendingWidgetOption = null
        pendingAppWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.onContactsPermissionChanged()
    }

    fun requestAddWidget(option: WidgetProviderOption) {
        val id = appWidgetHost.allocateAppWidgetId()
        val provider = ComponentName(option.providerPackage, option.providerClass)
        val bound = runCatching { appWidgetManager.bindAppWidgetIdIfAllowed(id, provider) }
            .getOrDefault(false)
        if (bound) {
            viewModel.addWidget(
                WidgetData(
                    id = UUID.randomUUID().toString(),
                    appWidgetId = id,
                    providerPackage = option.providerPackage,
                    providerClass = option.providerClass,
                    label = option.label,
                    page = 0,
                    colSpan = option.defaultColSpan,
                    rowSpan = option.defaultRowSpan
                )
            )
        } else {
            pendingWidgetOption = option
            pendingAppWidgetId = id
            val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            }
            runCatching { bindWidgetLauncher.launch(bindIntent) }.onFailure {
                runCatching { appWidgetHost.deleteAppWidgetId(id) }
            }
        }
    }

    fun openHiddenAppsGuarded() {
        if (uiState.settings.hasPinLock) {
            pinDialogState = PinDialogMode.VERIFY to { showHiddenAppsSheet = true }
        } else {
            showHiddenAppsSheet = true
        }
    }

    val openedFolder = remember(uiState.homeLayout.folders, openedFolderId) {
        uiState.homeLayout.folders.firstOrNull { it.id == openedFolderId }
    }
    val appsByKey = remember(uiState.visibleApps) {
        uiState.visibleApps.associateBy { it.componentKey }
    }

    LaunchedEffect(showWidgetPicker) {
        if (showWidgetPicker) viewModel.refreshWidgets()
    }

    val extraBlurDp = when {
        isDrawerOpen -> 16f
        openedFolder != null || contextMenuApp != null -> 14f
        else -> 0f
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Live breathing wallpaper backdrop behind Home & overlays
        if (currentScreen == AppScreen.HOME) {
            WallpaperLayer(
                settings = uiState.settings,
                scrollFraction = pagerScrollFraction,
                extraBlurDp = extraBlurDp
            )
        }

        AnimatedContent(
            targetState = currentScreen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "root_screen_transition"
        ) { screen ->
            when (screen) {
                AppScreen.HOME -> {
                    HomeScreen(
                        uiState = uiState,
                        appWidgetHost = appWidgetHost,
                        isEditingLayout = isEditingLayout,
                        onToggleEditLayout = { isEditingLayout = it },
                        loadIcon = viewModel::loadIconBitmap,
                        onLaunchApp = viewModel::launchApp,
                        onLongPressApp = { contextMenuApp = it },
                        onOpenFolder = { openedFolderId = it.id },
                        onLongPressEmptySpace = { showEmptySpaceSheet = true },
                        onOpenDrawer = { isDrawerOpen = true },
                        onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                        onSwipeDown = { viewModel.expandNotificationShade(context) },
                        onDoubleTapEmptySpace = {
                            if (!viewModel.lockScreen()) {
                                showAccessibilityPrompt = true
                            }
                        },
                        onAddPage = viewModel::addPage,
                        onResizeWidget = viewModel::resizeWidget,
                        onRemoveWidget = viewModel::removeWidget,
                        onPagerFractionChanged = { pagerScrollFraction = it }
                    )
                }

                AppScreen.SETTINGS -> {
                    SettingsScreen(
                        uiState = uiState,
                        loadIcon = viewModel::loadIconBitmap,
                        onBack = { currentScreen = AppScreen.HOME },
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetDynamicColor = viewModel::setDynamicColor,
                        onOpenWallpaperPicker = { showWallpaperPicker = true },
                        onSelectIconPack = viewModel::setIconPack,
                        onSetShowLabels = viewModel::setShowIconLabels,
                        onSetGridSize = viewModel::setGridSize,
                        onSetDockCount = viewModel::setDockCount,
                        onSetDrawerViewMode = viewModel::setDrawerViewMode,
                        onSetSwipeDown = viewModel::setSwipeDownNotifications,
                        onSetDoubleTapLock = viewModel::setDoubleTapLock,
                        onSetSwipeUp = viewModel::setSwipeUpDrawer,
                        onOpenHiddenApps = { openHiddenAppsGuarded() },
                        onRequestCreatePin = {
                            if (uiState.settings.hasPinLock) {
                                pinDialogState = PinDialogMode.VERIFY to {
                                    pinDialogState = PinDialogMode.CREATE to {}
                                }
                            } else {
                                pinDialogState = PinDialogMode.CREATE to {}
                            }
                        },
                        onRequestRemovePin = {
                            pinDialogState = PinDialogMode.VERIFY to {
                                viewModel.removePin()
                            }
                        }
                    )
                }
            }
        }

        // App Drawer with universal search & A-Z fast-scroll
        if (currentScreen == AppScreen.HOME) {
            AppDrawerSheet(
                visible = isDrawerOpen,
                uiState = uiState,
                loadIcon = viewModel::loadIconBitmap,
                onDismiss = {
                    isDrawerOpen = false
                    viewModel.updateSearchQuery("")
                },
                onQueryChange = viewModel::updateSearchQuery,
                onToggleViewMode = viewModel::setDrawerViewMode,
                onLaunchApp = viewModel::launchApp,
                onLongPressApp = { contextMenuApp = it },
                onOpenContact = viewModel::openContact,
                onRequestContactsPermission = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                onOpenSettingShortcut = viewModel::openSettingShortcut,
                onOpenWebSearch = viewModel::openWebSearch,
                onOpenHiddenApps = { openHiddenAppsGuarded() }
            )
        }

        // Zoom-in Folder Overlay
        FolderOverlay(
            folder = openedFolder,
            appsByKey = appsByKey,
            iconPackVersion = uiState.iconPackVersion,
            loadIcon = viewModel::loadIconBitmap,
            onDismiss = { openedFolderId = null },
            onLaunchApp = viewModel::launchApp,
            onRemoveAppFromFolder = viewModel::removeAppFromFolder,
            onRenameFolder = viewModel::renameFolder,
            onUngroupFolder = viewModel::ungroupFolder
        )

        // Long-press App Context Menu
        val isContextAppOnHome = contextMenuApp?.let { target ->
            uiState.homeLayout.homeApps.any { it.componentKey == target.componentKey } ||
                target.componentKey in uiState.homeLayout.dockApps
        } ?: false
        AppContextMenuOverlay(
            app = contextMenuApp,
            folders = uiState.homeLayout.folders,
            isOnHome = isContextAppOnHome,
            onDismiss = { contextMenuApp = null },
            onLaunch = viewModel::launchApp,
            onAppInfo = { viewModel.openAppInfo(it.packageName) },
            onUninstall = { viewModel.uninstallApp(it.packageName) },
            onPinToDock = { viewModel.pinAppToDock(it.componentKey) },
            onCreateFolder = { viewModel.createFolderWithApp(it.componentKey) },
            onAddToFolder = { folder, app -> viewModel.addAppToFolder(folder.id, app.componentKey) },
            onRemoveFromHome = { viewModel.removeAppFromHome(it.componentKey) },
            onHideApp = { viewModel.hideApp(it.componentKey) }
        )

        // Bottom sheets
        if (showEmptySpaceSheet) {
            EmptySpaceActionsSheet(
                onDismiss = { showEmptySpaceSheet = false },
                onOpenWallpaper = { showWallpaperPicker = true },
                onOpenWidgets = { showWidgetPicker = true },
                onToggleEditLayout = { isEditingLayout = true },
                onOpenSettings = { currentScreen = AppScreen.SETTINGS }
            )
        }

        if (showWallpaperPicker) {
            WallpaperPickerSheet(
                settings = uiState.settings,
                onDismiss = { showWallpaperPicker = false },
                onSelectWallpaper = viewModel::setWallpaper,
                onBlurChanged = viewModel::setWallpaperBlur,
                onDimChanged = viewModel::setWallpaperDim,
                onBreathingParallaxChanged = viewModel::setBreathingParallax
            )
        }

        if (showWidgetPicker) {
            WidgetPickerSheet(
                providers = uiState.availableWidgets,
                onDismiss = { showWidgetPicker = false },
                onSelectWidget = ::requestAddWidget
            )
        }

        if (showHiddenAppsSheet) {
            HiddenAppsSheet(
                hiddenApps = uiState.hiddenAppInfos,
                iconPackVersion = uiState.iconPackVersion,
                loadIcon = viewModel::loadIconBitmap,
                onDismiss = { showHiddenAppsSheet = false },
                onLaunchApp = {
                    showHiddenAppsSheet = false
                    viewModel.launchApp(it)
                },
                onUnhideApp = viewModel::unhideApp
            )
        }

        pinDialogState?.let { (mode, onVerified) ->
            PinLockDialog(
                mode = mode,
                onDismiss = { pinDialogState = null },
                onVerifyPin = viewModel::verifyPin,
                onCreatePin = viewModel::createOrUpdatePin,
                onSuccess = {
                    pinDialogState = null
                    onVerified()
                }
            )
        }

        if (showAccessibilityPrompt) {
            AlertDialog(
                onDismissRequest = { showAccessibilityPrompt = false },
                title = { Text(stringResource(R.string.accessibility_service_label)) },
                text = { Text(stringResource(R.string.accessibility_prompt_lock)) },
                confirmButton = {
                    TextButton(onClick = {
                        showAccessibilityPrompt = false
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) {
                        Text(stringResource(R.string.settings_open_accessibility))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAccessibilityPrompt = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }
    }
}
