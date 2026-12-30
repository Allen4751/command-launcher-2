package com.example

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import com.example.ui.theme.usesLightWallpaperText
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.MaterialTheme
import android.Manifest
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AppInfo
import com.example.domain.AppScreen
import com.example.domain.SwipeDownAction
import com.example.domain.WidgetData
import com.example.domain.WidgetProviderOption
import com.example.service.UpdateScheduler
import com.example.ui.drawer.AppDrawerSheet
import com.example.ui.home.AppContextMenuOverlay
import com.example.ui.home.EmptySpaceActionsSheet
import com.example.ui.home.FolderOverlay
import com.example.ui.home.GlassNotificationBanner
import com.example.ui.home.GlassNotificationCenter
import com.example.ui.home.HomeScreen
import com.example.ui.home.QuickThemeSheet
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
private const val REQUEST_CONFIGURE_WIDGET = 2049

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()
    private lateinit var appWidgetHost: AppWidgetHost
    private lateinit var appWidgetManager: AppWidgetManager
    private val homePressCount = mutableIntStateOf(0)
    private val leftCount = mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePressCount.intValue++
    }

    private var pendingConfigure: Pair<Int, (Boolean) -> Unit>? = null

    /** Opens the widget's own setup screen when it requires one, then reports whether to keep it. */
    private fun configureWidget(appWidgetId: Int, onDone: (Boolean) -> Unit) {
        val info = appWidgetManager.getAppWidgetInfo(appWidgetId)
        val optional = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info != null &&
            (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
        if (info?.configure == null || optional) {
            onDone(true)
            return
        }
        pendingConfigure = appWidgetId to onDone
        runCatching {
            appWidgetHost.startAppWidgetConfigureActivityForResult(
                this, appWidgetId, 0, REQUEST_CONFIGURE_WIDGET, null
            )
        }.onFailure {
            pendingConfigure = null
            onDone(true)
        }
    }

    @Deprecated("AppWidgetHost only reports configuration results through this callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_CONFIGURE_WIDGET) {
            @Suppress("DEPRECATION")
            super.onActivityResult(requestCode, resultCode, data)
            return
        }
        pendingConfigure?.second?.invoke(resultCode == RESULT_OK)
        pendingConfigure = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appWidgetManager = AppWidgetManager.getInstance(this)
        appWidgetHost = AppWidgetHost(this, AURA_APPWIDGET_HOST_ID)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            AuraLauncherTheme(
                themeMode = uiState.settings.themeMode,
                dynamicColor = uiState.settings.dynamicColor
            ) {
                AuraLauncherRoot(
                    viewModel = viewModel,
                    appWidgetHost = appWidgetHost,
                    appWidgetManager = appWidgetManager,
                    configureWidget = ::configureWidget,
                    homePressCount = homePressCount.intValue,
                    leftCount = leftCount.intValue
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { appWidgetHost.startListening() }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStatusOnResume(this)
    }

    override fun onStop() {
        runCatching { appWidgetHost.stopListening() }
        leftCount.intValue++
        super.onStop()
    }
}

@Composable
private fun AuraLauncherRoot(
    viewModel: LauncherViewModel,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    configureWidget: (Int, (Boolean) -> Unit) -> Unit,
    homePressCount: Int,
    leftCount: Int
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }
    var isDrawerOpen by remember { mutableStateOf(false) }
    var isNotificationsOpen by remember { mutableStateOf(false) }
    var isEditingLayout by remember { mutableStateOf(false) }
    var openedFolderId by remember { mutableStateOf<String?>(null) }
    var contextMenuApp by remember { mutableStateOf<AppInfo?>(null) }
    var swipeAppFor by remember { mutableStateOf<AppInfo?>(null) }
    var showEmptySpaceSheet by remember { mutableStateOf(false) }
    var showQuickThemeSheet by remember { mutableStateOf(false) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    var showWidgetPicker by remember { mutableStateOf(false) }
    var showHiddenAppsSheet by remember { mutableStateOf(false) }
    var showAccessibilityPrompt by remember { mutableStateOf(false) }
    var pinDialogState by remember { mutableStateOf<Pair<PinDialogMode, () -> Unit>?>(null) }
    var homePage by remember { mutableStateOf(0) }
    val pagerScrollFraction = remember { mutableFloatStateOf(0.5f) }
    var previewBlurDp by remember { mutableStateOf<Float?>(null) }
    var previewDimAlpha by remember { mutableStateOf<Float?>(null) }

    var pendingWidgetOption by remember { mutableStateOf<WidgetProviderOption?>(null) }
    var pendingAppWidgetId by remember { mutableStateOf(AppWidgetManager.INVALID_APPWIDGET_ID) }

    fun finishAddWidget(option: WidgetProviderOption, id: Int) {
        configureWidget(id) { keep ->
            if (keep) {
                viewModel.addWidget(
                    WidgetData(
                        id = UUID.randomUUID().toString(),
                        appWidgetId = id,
                        providerPackage = option.providerPackage,
                        providerClass = option.providerClass,
                        label = option.label,
                        page = homePage.coerceAtMost((uiState.homeLayout.pageCount - 1).coerceAtLeast(0)),
                        colSpan = option.defaultColSpan,
                        rowSpan = option.defaultRowSpan
                    )
                )
            } else {
                runCatching { appWidgetHost.deleteAppWidgetId(id) }
            }
        }
    }

    val bindWidgetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val option = pendingWidgetOption
        val id = pendingAppWidgetId
        if (result.resultCode == android.app.Activity.RESULT_OK && option != null &&
            id != AppWidgetManager.INVALID_APPWIDGET_ID
        ) {
            finishAddWidget(option, id)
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
            finishAddWidget(option, id)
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

    // The drawer and folders stay up while an app opens, so home doesn't flash past first.
    // They are closed once the launcher is out of sight, before it is next drawn.
    remember(leftCount) {
        if (leftCount > 0) {
            isDrawerOpen = false
            openedFolderId = null
            showHiddenAppsSheet = false
            viewModel.updateSearchQuery("")
        }
        leftCount
    }

    val openedFolder = remember(uiState.homeLayout.folders, openedFolderId) {
        uiState.homeLayout.folders.firstOrNull { it.id == openedFolderId }
    }
    val appsByKey = remember(uiState.visibleApps) {
        uiState.visibleApps.associateBy { it.componentKey }
    }
    val appsByPackage = remember(uiState.allApps) {
        uiState.allApps.associateBy { it.packageName }
    }

    var wasEditing by remember { mutableStateOf(false) }
    LaunchedEffect(isEditingLayout) {
        if (wasEditing && !isEditingLayout) viewModel.removeEmptyPages()
        wasEditing = isEditingLayout
    }

    // Back never leaves the launcher; overlays registered later take priority over this.
    BackHandler {
        if (currentScreen != AppScreen.HOME) currentScreen = AppScreen.HOME
        else isEditingLayout = false
    }

    // Pressing the system Home button returns to a clean home screen.
    LaunchedEffect(homePressCount) {
        if (homePressCount == 0) return@LaunchedEffect
        currentScreen = AppScreen.HOME
        isDrawerOpen = false
        isNotificationsOpen = false
        isEditingLayout = false
        openedFolderId = null
        contextMenuApp = null
        swipeAppFor = null
        showEmptySpaceSheet = false
        showQuickThemeSheet = false
        showWallpaperPicker = false
        showWidgetPicker = false
        showHiddenAppsSheet = false
        showAccessibilityPrompt = false
        pinDialogState = null
        viewModel.updateSearchQuery("")
    }

    LaunchedEffect(showWidgetPicker) {
        if (showWidgetPicker) viewModel.refreshWidgets()
    }

    LaunchedEffect(uiState.updateConfig.autoCheckEnabled, uiState.updateConfig.checkIntervalHours) {
        kotlinx.coroutines.delay(1500L)
        UpdateScheduler.schedule(
            context,
            uiState.updateConfig.autoCheckEnabled,
            uiState.updateConfig.checkIntervalHours
        )
    }

    val isOverlayActive = isDrawerOpen || isNotificationsOpen || openedFolder != null || contextMenuApp != null
    val extraBlurDp = when {
        uiState.settings.performanceMode -> 0f
        isNotificationsOpen -> 28f
        isDrawerOpen -> 20f
        openedFolder != null || contextMenuApp != null -> 18f
        else -> 0f
    }
    val homeAlphaState = animateFloatAsState(
        targetValue = when {
            isNotificationsOpen -> 0f
            isDrawerOpen -> 0f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 220),
        label = "home_overlay_alpha"
    )
    val homeScaleState = animateFloatAsState(
        targetValue = if (isNotificationsOpen || isDrawerOpen) 0.94f else 1f,
        animationSpec = tween(durationMillis = 240),
        label = "home_overlay_scale"
    )

    // Status/navigation bar icons follow whatever is behind them.
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val onWallpaper = currentScreen == AppScreen.HOME && !isDrawerOpen && !isNotificationsOpen
    val lightBarIcons = if (onWallpaper) {
        usesLightWallpaperText(
            uiState.settings.wallpaperSource,
            darkTheme,
            uiState.settings.wallpaperDimAlpha
        )
    } else {
        darkTheme
    }
    val view = LocalView.current
    DisposableEffect(lightBarIcons) {
        (view.context as? android.app.Activity)?.window?.let { window ->
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !lightBarIcons
            controller.isAppearanceLightNavigationBars = !lightBarIcons
        }
        onDispose {}
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (currentScreen == AppScreen.HOME) {
            WallpaperLayer(
                settings = uiState.settings,
                scrollFractionProvider = { pagerScrollFraction.floatValue },
                extraBlurDp = extraBlurDp,
                isOverlayActive = isOverlayActive,
                previewBlurDp = previewBlurDp,
                previewDimAlpha = previewDimAlpha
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
                        isOverlayActive = isOverlayActive,
                        onToggleEditLayout = { isEditingLayout = it },
                        getCachedIcon = viewModel::getCachedIconBitmap,
                        loadIcon = viewModel::loadIconBitmap,
                        onLaunchApp = viewModel::launchApp,
                        onLongPressApp = { if (!isOverlayActive) contextMenuApp = it },
                        onOpenFolder = { if (!isOverlayActive) openedFolderId = it.id },
                        onLongPressEmptySpace = { if (!isOverlayActive) showEmptySpaceSheet = true },
                        onOpenDrawer = {
                            if (!isNotificationsOpen) {
                                isDrawerOpen = true
                            }
                        },
                        onOpenNotifications = {
                            if (!isDrawerOpen) {
                                isNotificationsOpen = true
                            }
                        },
                        onOpenSettings = {
                            isDrawerOpen = false
                            isNotificationsOpen = false
                            currentScreen = AppScreen.SETTINGS
                        },
                        onSwipeDown = {
                            if (!isDrawerOpen) {
                                if (uiState.settings.swipeDownAction == SwipeDownAction.GLASS_NOTIFICATIONS) {
                                    isNotificationsOpen = true
                                } else {
                                    viewModel.expandNotificationShade(context)
                                }
                            }
                        },
                        onDoubleTapEmptySpace = {
                            if (!isOverlayActive && !viewModel.lockScreen()) {
                                showAccessibilityPrompt = true
                            }
                        },
                        onAddPage = viewModel::addPage,
                        onResizeWidget = viewModel::resizeWidget,
                        onRemoveWidget = { widgetId ->
                            uiState.homeLayout.widgets.firstOrNull { it.id == widgetId }?.let {
                                runCatching { appWidgetHost.deleteAppWidgetId(it.appWidgetId) }
                            }
                            viewModel.removeWidget(widgetId)
                        },
                        onPagerFractionChanged = { pagerScrollFraction.floatValue = it },
                        onPageChanged = { homePage = it },
                        onMoveItem = viewModel::moveHomeItem,
                        onGroupItems = viewModel::groupItems,
                        onMoveToDock = viewModel::moveToDock,
                        onMoveFromDock = viewModel::moveFromDock,
                        modifier = Modifier.graphicsLayer {
                            alpha = homeAlphaState.value
                            scaleX = homeScaleState.value
                            scaleY = homeScaleState.value
                        }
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
                        onSetShowBadges = viewModel::setShowNotificationBadges,
                        onSetPerformanceMode = viewModel::setPerformanceMode,
                        onSetGridSize = viewModel::setGridSize,
                        onSetDockCount = viewModel::setDockCount,
                        onSetDrawerViewMode = viewModel::setDrawerViewMode,
                        onSetSwipeDown = viewModel::setSwipeDownNotifications,
                        onSetSwipeDownAction = viewModel::setSwipeDownAction,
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
                        },
                        onCheckForUpdates = viewModel::checkForUpdatesNow,
                        onToggleAutoCheckUpdates = { enabled ->
                            viewModel.setUpdateAutoCheck(context, enabled)
                        },
                        onSaveUpdateRepoConfig = viewModel::saveUpdateRepoConfig,
                        onInstallUpdate = viewModel::installUpdate
                    )
                }
            }
        }

        // Live floating frosted-glass notification banner on Home
        if (currentScreen == AppScreen.HOME && !isNotificationsOpen && !isDrawerOpen) {
            GlassNotificationBanner(
                notification = uiState.latestBannerNotification,
                appsByPackage = appsByPackage,
                iconPackVersion = uiState.iconPackVersion,
                getCachedIcon = viewModel::getCachedIconBitmap,
                loadIcon = viewModel::loadIconBitmap,
                onOpen = viewModel::openNotification,
                onDismiss = viewModel::dismissBanner,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        // Frosted-glass Control & Notification Center overlay (never shown simultaneously with Drawer)
        if (currentScreen == AppScreen.HOME) {
            GlassNotificationCenter(
                visible = isNotificationsOpen && !isDrawerOpen,
                hasPermission = uiState.hasNotificationAccess,
                notifications = uiState.activeNotifications,
                appsByPackage = appsByPackage,
                iconPackVersion = uiState.iconPackVersion,
                getCachedIcon = viewModel::getCachedIconBitmap,
                loadIcon = viewModel::loadIconBitmap,
                onDismiss = { isNotificationsOpen = false },
                onOpenNotification = viewModel::openNotification,
                onDismissNotification = viewModel::dismissNotification,
                onClearAll = viewModel::clearAllNotifications,
                onOpenSystemShade = { viewModel.expandNotificationShade(context) }
            )
        }

        key(leftCount) {
            // App Drawer with recent apps, calculator, universal search, and A-Z fast-scroll
            if (currentScreen == AppScreen.HOME) {
                AppDrawerSheet(
                    visible = isDrawerOpen && !isNotificationsOpen,
                    uiState = uiState,
                    getCachedIcon = viewModel::getCachedIconBitmap,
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
        }

        key(leftCount) {
            // Zoom-in Folder Overlay
            FolderOverlay(
                folder = openedFolder,
                appsByKey = appsByKey,
                iconPackVersion = uiState.iconPackVersion,
                getCachedIcon = viewModel::getCachedIconBitmap,
                loadIcon = viewModel::loadIconBitmap,
                onDismiss = { openedFolderId = null },
                onLaunchApp = { viewModel.launchApp(it) },
                onRemoveAppFromFolder = viewModel::removeAppFromFolder,
                onRenameFolder = viewModel::renameFolder,
                onUngroupFolder = viewModel::ungroupFolder
            )
        }

        // Long-press App Context Menu
        val isContextAppOnHome = contextMenuApp?.let { target ->
            uiState.homeLayout.homeApps.any { it.componentKey == target.componentKey } ||
                target.componentKey in uiState.homeLayout.dockApps
        } ?: false
        AppContextMenuOverlay(
            app = contextMenuApp,
            folders = uiState.homeLayout.folders,
            isOnHome = isContextAppOnHome,
            isOnHomeGrid = contextMenuApp?.let { target ->
                uiState.homeLayout.homeApps.any { it.componentKey == target.componentKey } ||
                    uiState.homeLayout.folders.any { target.componentKey in it.appKeys }
            } ?: false,
            onMove = {
                isDrawerOpen = false
                viewModel.updateSearchQuery("")
                isEditingLayout = true
            },
            isInDock = contextMenuApp?.componentKey in uiState.homeLayout.dockApps,
            onRemoveFromDock = { viewModel.removeFromDock(it.componentKey) },
            onChooseSwipeApp = { swipeAppFor = it },
            onAddToHome = {
                viewModel.addAppToHome(it.componentKey, homePage)
                isDrawerOpen = false
                viewModel.updateSearchQuery("")
            },
            onDismiss = { contextMenuApp = null },
            onLaunch = { viewModel.launchApp(it) },
            onAppInfo = { viewModel.openAppInfo(it.packageName) },
            onUninstall = { viewModel.uninstallApp(it.packageName) },
            onPinToDock = { viewModel.pinAppToDock(it.componentKey) },
            onCreateFolder = { viewModel.createFolderWithApp(it.componentKey) },
            onAddToFolder = { folder, app -> viewModel.addAppToFolder(folder.id, app.componentKey) },
            onRemoveFromHome = { viewModel.removeAppFromHome(it.componentKey) },
            onHideApp = { viewModel.hideApp(it.componentKey) }
        )

        swipeAppFor?.let { dockApp ->
            val current = uiState.settings.dockSwipeApps[dockApp.componentKey]
            fun choose(appKey: String?) {
                viewModel.setDockSwipeApp(dockApp.componentKey, appKey)
                swipeAppFor = null
            }
            AlertDialog(
                onDismissRequest = { swipeAppFor = null },
                title = { Text("Swipe up on ${dockApp.label} opens") },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        item { SwipeAppRow("Nothing (open app drawer)", current == null) { choose(null) } }
                        items(uiState.visibleApps, key = { it.componentKey }) { app ->
                            SwipeAppRow(app.label, app.componentKey == current) { choose(app.componentKey) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { swipeAppFor = null }) { Text("Cancel") } }
            )
        }

        // Long-press Empty Space Quick Menu
        if (showEmptySpaceSheet) {
            EmptySpaceActionsSheet(
                onDismiss = { showEmptySpaceSheet = false },
                onOpenWidgets = { showWidgetPicker = true },
                onOpenTheme = { showQuickThemeSheet = true },
                onOpenSettings = {
                    isDrawerOpen = false
                    isNotificationsOpen = false
                    currentScreen = AppScreen.SETTINGS
                },
                onOpenWallpaper = { showWallpaperPicker = true },
                onOpenNotifications = {
                    isDrawerOpen = false
                    isNotificationsOpen = true
                },
                onToggleEditLayout = { isEditingLayout = true }
            )
        }

        if (showQuickThemeSheet) {
            QuickThemeSheet(
                settings = uiState.settings,
                onDismiss = { showQuickThemeSheet = false },
                onSetThemeMode = viewModel::setThemeMode,
                onSetDynamicColor = viewModel::setDynamicColor,
                onSetPerformanceMode = viewModel::setPerformanceMode,
                onOpenWallpaperPicker = { showWallpaperPicker = true }
            )
        }

        if (showWallpaperPicker) {
            WallpaperPickerSheet(
                settings = uiState.settings,
                onDismiss = { showWallpaperPicker = false },
                onSelectWallpaper = viewModel::setWallpaper,
                onAddRotationUris = viewModel::addRotationWallpapers,
                onRemoveRotationUri = viewModel::removeRotationWallpaper,
                onSelectRotationIndex = viewModel::setActiveRotationIndex,
                onClearRotationUris = viewModel::clearRotationWallpapers,
                onSetRotationInterval = viewModel::setWallpaperRotationInterval,
                onRotateNow = viewModel::rotateWallpaperNow,
                onBlurPreview = { previewBlurDp = it },
                onDimPreview = { previewDimAlpha = it },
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
                    viewModel.launchApp(it)
                },
                onUnhideApp = viewModel::unhideApp
            )
        }

        pinDialogState?.let { (mode, onVerified) ->
            // key(mode) gives the "new PIN" step a fresh keypad after verifying the old one.
            key(mode) { PinLockDialog(
                mode = mode,
                onDismiss = { pinDialogState = null },
                onVerifyPin = viewModel::verifyPin,
                onCreatePin = viewModel::createOrUpdatePin,
                onSuccess = {
                    pinDialogState = null
                    onVerified()
                }
            ) }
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

@Composable
private fun SwipeAppRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = if (selected) "✓  $label" else label,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    )
}
