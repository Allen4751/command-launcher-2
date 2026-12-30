package com.example.ui.viewmodel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import com.example.domain.HomeLayoutOps
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppRepository
import com.example.data.CalculatorEvaluator
import com.example.data.IconPackManager
import com.example.data.LauncherPreferencesRepository
import com.example.data.SearchRepository
import com.example.data.SecurityHelper
import com.example.data.UpdateInstaller
import com.example.data.UpdateRepository
import com.example.domain.AppInfo
import com.example.domain.DrawerViewMode
import com.example.domain.FolderData
import com.example.domain.HomeAppSlot
import com.example.domain.HomeLayoutState
import com.example.domain.IconPackInfo
import com.example.domain.LauncherNotification
import com.example.domain.LauncherSettings
import com.example.domain.SearchItem
import com.example.domain.SwipeDownAction
import com.example.domain.ThemeMode
import com.example.domain.UpdateCheckConfig
import com.example.domain.UpdateStatus
import com.example.domain.WallpaperRotationInterval
import com.example.domain.WallpaperSource
import com.example.domain.WidgetData
import com.example.domain.WidgetProviderOption
import com.example.service.AuraAccessibilityService
import com.example.service.AuraNotificationListenerService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class LauncherUiState(
    val isLoading: Boolean = true,
    val allApps: List<AppInfo> = emptyList(),
    val visibleApps: List<AppInfo> = emptyList(),
    val recentApps: List<AppInfo> = emptyList(),
    val hiddenAppInfos: List<AppInfo> = emptyList(),
    val homeLayout: HomeLayoutState = HomeLayoutState(),
    val settings: LauncherSettings = LauncherSettings(),
    val iconPacks: List<IconPackInfo> = emptyList(),
    val iconPackVersion: Int = 0,
    val availableWidgets: List<WidgetProviderOption> = emptyList(),
    val searchQuery: String = "",
    val calculatorResult: SearchItem.CalculatorResult? = null,
    val contactResults: List<SearchItem.ContactItem> = emptyList(),
    val settingResults: List<SearchItem.SettingShortcut> = emptyList(),
    val hasContactsPermission: Boolean = false,
    val isDefaultLauncher: Boolean = false,
    val activeNotifications: List<LauncherNotification> = emptyList(),
    val notificationBadgeCounts: Map<String, Int> = emptyMap(),
    val bannerNotifications: List<LauncherNotification> = emptyList(),
    val hasNotificationAccess: Boolean = false,
    val updateConfig: UpdateCheckConfig = UpdateCheckConfig(),
    val updateStatus: UpdateStatus = UpdateStatus.Idle,
    val updateDownloadPercent: Int? = null,
    val updateInstallMessage: String? = null,
)

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val prefsRepository: LauncherPreferencesRepository,
    private val iconPackManager: IconPackManager,
    private val searchRepository: SearchRepository,
    private val securityHelper: SecurityHelper,
    private val updateInstaller: UpdateInstaller,
    private val updateRepository: UpdateRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private val _allAppsFlow = MutableStateFlow<List<AppInfo>>(emptyList())
    private var searchJob: Job? = null
    private var rotationJob: Job? = null
    private var lastPreloadedKey: String? = null

    init {
        observePreferencesAndApps()
        observeNotifications()
        observeUpdateConfig()
        observePackageChanges()
        observeIconPackChanges()
        startWallpaperRotationTicker()
        loadAppsFastStartup()
        viewModelScope.launch {
            delay(650L)
            refreshIconPacks()
        }
    }

    private fun loadAppsFastStartup() {
        viewModelScope.launch {
            val cached = appRepository.loadCachedApps()
            if (cached.isNotEmpty()) {
                _allAppsFlow.value = cached
            }
            val fresh = appRepository.loadInstalledApps()
            if (fresh != _allAppsFlow.value) {
                _allAppsFlow.value = fresh
            }
            placeNewApps(fresh)
            _uiState.update {
                it.copy(
                    isDefaultLauncher = appRepository.isDefaultLauncher(),
                    hasContactsPermission = searchRepository.hasContactsPermission()
                )
            }
        }
    }

    private fun observePreferencesAndApps() {
        viewModelScope.launch {
            combine(
                _allAppsFlow,
                prefsRepository.settingsFlow,
                prefsRepository.homeLayoutFlow
            ) { apps, settings, layout ->
                Triple(apps, settings, layout)
            }.collect { (apps, settings, layout) ->
                val visibleApps = apps.filter { it.componentKey !in settings.hiddenApps }
                val hiddenApps = apps.filter { it.componentKey in settings.hiddenApps }
                val appsByKey = visibleApps.associateBy { it.componentKey }
                val recents = settings.recentAppKeys.mapNotNull { appsByKey[it] }.take(4)

                val effectiveLayout = if (apps.isNotEmpty() && !layout.initialized) {
                    buildDefaultLayout(apps, settings).also { built ->
                        viewModelScope.launch { prefsRepository.saveHomeLayout(built) }
                    }
                } else {
                    layout
                }
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        allApps = apps,
                        visibleApps = visibleApps,
                        recentApps = recents,
                        hiddenAppInfos = hiddenApps,
                        settings = settings,
                        homeLayout = effectiveLayout,
                        hasContactsPermission = searchRepository.hasContactsPermission(),
                        isDefaultLauncher = appRepository.isDefaultLauncher()
                    )
                }
                val preloadKey = "${settings.iconPackPackage.orEmpty()}::${visibleApps.size}::${visibleApps.firstOrNull()?.componentKey.orEmpty()}"
                if (visibleApps.isNotEmpty() && preloadKey != lastPreloadedKey) {
                    lastPreloadedKey = preloadKey
                    val dockKeys = effectiveLayout.dockApps.toSet()
                    val page0Keys = effectiveLayout.homeApps.filter { it.page == 0 }.map { it.componentKey }.toSet()
                    val prioritized = (
                        visibleApps.filter { it.componentKey in dockKeys } +
                            visibleApps.filter { it.componentKey in page0Keys && it.componentKey !in dockKeys } +
                            visibleApps.filter { it.componentKey !in dockKeys && it.componentKey !in page0Keys }
                        )
                    viewModelScope.launch {
                        appRepository.preloadIcons(prioritized, settings.iconPackPackage)
                    }
                }
            }
        }
    }

    private fun observeNotifications() {
        viewModelScope.launch {
            combine(
                AuraNotificationListenerService.notifications,
                AuraNotificationListenerService.badgeCounts,
                AuraNotificationListenerService.banners,
                AuraNotificationListenerService.isConnected
            ) { list, badges, banners, connected ->
                NotificationSnapshot(list, badges, banners, connected)
            }.collect { snap ->
                _uiState.update { state ->
                    state.copy(
                        activeNotifications = snap.notifications,
                        notificationBadgeCounts = snap.badges,
                        bannerNotifications = snap.banners,
                        hasNotificationAccess = snap.connected
                    )
                }
            }
        }
    }

    private data class NotificationSnapshot(
        val notifications: List<LauncherNotification>,
        val badges: Map<String, Int>,
        val banners: List<LauncherNotification>,
        val connected: Boolean
    )

    private fun observeUpdateConfig() {
        viewModelScope.launch {
            prefsRepository.updateConfigFlow.collect { config ->
                _uiState.update { it.copy(updateConfig = config) }
            }
        }
    }

    fun checkForUpdatesNow() {
        if (_uiState.value.updateStatus is UpdateStatus.Checking) return
        viewModelScope.launch {
            _uiState.update { it.copy(updateStatus = UpdateStatus.Checking) }
            val result = updateRepository.checkForUpdates(
                config = _uiState.value.updateConfig,
                notifyIfFound = false
            )
            _uiState.update { it.copy(updateStatus = result) }
        }
    }

    /** One tap: download the release and open Android's install prompt. */
    fun installUpdate(url: String) {
        if (_uiState.value.updateDownloadPercent != null) return
        // Non-APK links (a release web page) can only be opened in the browser.
        if (!url.endsWith(".apk")) {
            updateRepository.openReleaseUrl(url)
            return
        }
        if (!updateInstaller.canInstall()) {
            _uiState.update {
                it.copy(updateInstallMessage = "Allow Aura to install apps, then come back and tap again.")
            }
            updateInstaller.openInstallPermissionSettings()
            return
        }
        _uiState.update { it.copy(updateDownloadPercent = 0, updateInstallMessage = null) }
        viewModelScope.launch {
            val message = try {
                val apk = updateInstaller.download(url) { percent ->
                    _uiState.update { it.copy(updateDownloadPercent = percent) }
                }
                if (updateInstaller.install(apk)) null else "Couldn't open the installer."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.localizedMessage ?: "Download failed."
            }
            _uiState.update { it.copy(updateDownloadPercent = null, updateInstallMessage = message) }
        }
    }

    fun setUpdateAutoCheck(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            val hours = _uiState.value.updateConfig.checkIntervalHours
            prefsRepository.setUpdateAutoCheck(enabled, hours)
            com.example.service.UpdateScheduler.schedule(context, enabled, hours)
        }
    }

    fun saveUpdateRepoConfig(owner: String, repo: String, branch: String) {
        viewModelScope.launch {
            prefsRepository.saveUpdateRepoConfig(owner, repo, branch)
            _uiState.update { it.copy(updateStatus = UpdateStatus.Idle) }
        }
    }

    fun openReleaseUrl(url: String) {
        updateRepository.openReleaseUrl(url)
    }

    private fun observePackageChanges() {
        viewModelScope.launch {
            appRepository.observePackageChanges().collect {
                appRepository.clearIconCache() // an updated app may ship a new icon
                _uiState.update { it.copy(iconPackVersion = it.iconPackVersion + 1) }
                refreshApps()
                refreshIconPacks()
            }
        }
    }

    private fun observeIconPackChanges() {
        viewModelScope.launch {
            prefsRepository.settingsFlow
                .map { it.iconPackPackage }
                .distinctUntilChanged()
                .collect { packPackage ->
                    iconPackManager.loadIconPack(packPackage)
                    _uiState.update { it.copy(iconPackVersion = it.iconPackVersion + 1) }
                }
        }
    }

    /**
     * Checks every 30 seconds (only while the ViewModel is alive) whether the user's wallpaper
     * rotation interval (10 min / 30 min / 60 min / 3 days) has elapsed, swapping seamlessly.
     */
    private fun startWallpaperRotationTicker() {
        rotationJob?.cancel()
        rotationJob = viewModelScope.launch {
            while (true) {
                delay(30_000L)
                checkAndRotateWallpaperIfDue()
            }
        }
    }

    fun checkAndRotateWallpaperIfDue() {
        val settings = _uiState.value.settings
        val interval = settings.wallpaperRotationInterval
        val uris = settings.wallpaperRotationUris
        if (interval == WallpaperRotationInterval.OFF || uris.size < 2) return
        if (settings.wallpaperSource != WallpaperSource.ROTATION) return

        val now = System.currentTimeMillis()
        if (now - settings.wallpaperLastRotatedAt >= interval.durationMillis) {
            val nextIdx = (settings.wallpaperRotationIndex + 1) % uris.size
            viewModelScope.launch {
                prefsRepository.setWallpaperRotationState(nextIdx, now)
            }
        }
    }

    fun refreshStatusOnResume(context: Context) {
        val notifGranted = AuraNotificationListenerService.isPermissionGranted(context)
        if (notifGranted) {
            if (AuraNotificationListenerService.isConnected.value) {
                AuraNotificationListenerService.forceRefresh()
            } else {
                // Android often drops the listener after an app update.
                AuraNotificationListenerService.requestReconnect(context)
            }
        }
        _uiState.update {
            it.copy(
                isDefaultLauncher = appRepository.isDefaultLauncher(),
                hasContactsPermission = searchRepository.hasContactsPermission(),
                hasNotificationAccess = notifGranted || AuraNotificationListenerService.isConnected.value
            )
        }
        checkAndRotateWallpaperIfDue()
    }

    fun refreshApps() {
        viewModelScope.launch {
            val apps = appRepository.loadInstalledApps()
            _allAppsFlow.value = apps
            placeNewApps(apps)
            _uiState.update {
                it.copy(
                    isDefaultLauncher = appRepository.isDefaultLauncher(),
                    hasContactsPermission = searchRepository.hasContactsPermission()
                )
            }
        }
    }

    fun refreshIconPacks() {
        viewModelScope.launch {
            val packs = iconPackManager.getInstalledIconPacks()
            _uiState.update { it.copy(iconPacks = packs) }
        }
    }

    fun refreshWidgets() {
        viewModelScope.launch {
            val settings = _uiState.value.settings
            val widgets = appRepository.getAvailableWidgets(settings.gridColumns, settings.gridRows)
            _uiState.update { it.copy(availableWidgets = widgets) }
        }
    }

    fun getCachedIconBitmap(app: AppInfo): Bitmap? {
        return appRepository.getCachedIconBitmap(app, _uiState.value.settings.iconPackPackage)
    }

    suspend fun loadIconBitmap(app: AppInfo): Bitmap? {
        return appRepository.getAppIconBitmap(app, _uiState.value.settings.iconPackPackage)
    }

    fun launchApp(app: AppInfo, sourceView: View? = null) {
        val launched = appRepository.launchApp(app, sourceView)
        if (launched) {
            viewModelScope.launch { prefsRepository.recordRecentApp(app.componentKey) }
        }
    }

    fun openAppInfo(packageName: String) {
        appRepository.openAppInfo(packageName)
    }

    fun uninstallApp(packageName: String) {
        appRepository.requestUninstall(packageName)
    }

    private fun buildDefaultLayout(apps: List<AppInfo>, settings: LauncherSettings): HomeLayoutState {
        val preferredDockKeywords = listOf("phone", "dialer", "message", "sms", "chrome", "browser", "camera", "music", "photos")
        val dockPicked = mutableListOf<AppInfo>()
        for (keyword in preferredDockKeywords) {
            if (dockPicked.size >= settings.dockCount) break
            val match = apps.firstOrNull { app ->
                app !in dockPicked && (
                    app.label.lowercase().contains(keyword) ||
                        app.packageName.lowercase().contains(keyword)
                    )
            }
            if (match != null) dockPicked.add(match)
        }
        if (dockPicked.size < settings.dockCount) {
            for (app in apps) {
                if (dockPicked.size >= settings.dockCount) break
                if (app !in dockPicked) dockPicked.add(app)
            }
        }

        val dockKeys = dockPicked.map { it.componentKey }
        val remaining = apps.filter { it.componentKey !in dockKeys }
        val pageCapacity = (settings.gridColumns * settings.gridRows).coerceAtLeast(16)
        val slots = remaining.take(pageCapacity * 2).mapIndexed { idx, app ->
            HomeAppSlot(
                componentKey = app.componentKey,
                page = idx / pageCapacity,
                position = idx % pageCapacity
            )
        }
        val totalPages = if (slots.any { it.page == 1 }) 2 else 1

        return HomeLayoutState(
            initialized = true,
            pageCount = totalPages.coerceAtLeast(1),
            homeApps = slots,
            dockApps = dockKeys,
            folders = emptyList(),
            widgets = emptyList()
        )
    }

    // ---- Folder & Layout Actions ----

    private fun updateLayout(transform: (HomeLayoutState) -> HomeLayoutState) {
        viewModelScope.launch {
            val next = transform(_uiState.value.homeLayout)
            prefsRepository.saveHomeLayout(next)
        }
    }

    fun removeAppFromHome(componentKey: String) {
        updateLayout { layout ->
            layout.copy(
                homeApps = layout.homeApps.filterNot { it.componentKey == componentKey },
                dockApps = layout.dockApps.filterNot { it == componentKey }
            )
        }
    }

    /** Puts an app on the page being viewed; if that page is full it flows onto the next one. */
    fun addAppToHome(componentKey: String, page: Int) {
        updateLayout { layout ->
            if (layout.homeApps.any { it.componentKey == componentKey }) return@updateLayout layout
            val target = page.coerceIn(0, (layout.pageCount - 1).coerceAtLeast(0))
            val taken = layout.homeApps.filter { it.page == target }.map { it.position } +
                layout.folders.filter { it.page == target }.map { it.position }
            val position = (taken.maxOrNull() ?: -1) + 1
            layout.copy(homeApps = layout.homeApps + HomeAppSlot(componentKey, target, position))
        }
    }

    fun moveHomeItem(id: String, targetId: String?, page: Int) {
        updateLayout { HomeLayoutOps.moveItem(it, id, targetId, page) }
    }

    fun moveToDock(key: String, targetKey: String?) {
        val installed = _uiState.value.allApps.map { it.componentKey }.toSet()
        val maxDock = _uiState.value.settings.dockCount
        updateLayout { HomeLayoutOps.moveToDock(it, key, targetKey, installed, maxDock) }
    }

    fun moveFromDock(key: String, targetId: String?, page: Int) {
        updateLayout { HomeLayoutOps.moveFromDock(it, key, targetId, page) }
    }

    private val newAppsMutex = Mutex()

    /** Puts apps installed since the last look onto the home screen. */
    private suspend fun placeNewApps(apps: List<AppInfo>) = newAppsMutex.withLock {
        if (apps.isEmpty()) return@withLock
        val installed = apps.map { it.componentKey }
        val known = prefsRepository.knownApps()
        // Remember apps that are only disabled or mid-update so they don't count as new later.
        val stillThere = known.filter { appRepository.isPackageInstalled(it.substringBefore('/')) }
        prefsRepository.saveKnownApps(stillThere.toSet() + installed)
        if (known.isEmpty()) return@withLock
        val added = installed.filterNot { it in known }
        val layout = prefsRepository.homeLayoutFlow.first()
        if (added.isNotEmpty() && layout.initialized) {
            prefsRepository.saveHomeLayout(HomeLayoutOps.addNewApps(layout, added))
        }
    }

    /** Drop one app on another to make a folder, or on a folder to add it. */
    fun groupItems(appKey: String, targetId: String) {
        updateLayout { layout ->
            if (appKey == targetId || layout.homeApps.none { it.componentKey == appKey }) {
                return@updateLayout layout
            }
            val folder = layout.folders.firstOrNull { it.id == targetId }
            val remaining = layout.homeApps.filterNot { it.componentKey == appKey }
            if (folder != null) {
                layout.copy(
                    homeApps = remaining,
                    folders = layout.folders.map {
                        if (it.id == targetId) it.copy(appKeys = (it.appKeys + appKey).distinct()) else it
                    }
                )
            } else {
                val target = layout.homeApps.firstOrNull { it.componentKey == targetId }
                    ?: return@updateLayout layout
                layout.copy(
                    homeApps = remaining.filterNot { it.componentKey == targetId },
                    folders = layout.folders + FolderData(
                        id = UUID.randomUUID().toString(),
                        name = "Folder",
                        page = target.page,
                        position = target.position,
                        appKeys = listOf(targetId, appKey)
                    )
                )
            }
        }
    }

    /** Closes up pages left with nothing on them after editing. */
    fun removeEmptyPages() {
        val installed = _uiState.value.allApps.map { it.componentKey }.toSet()
        if (installed.isEmpty()) return
        updateLayout { layout ->
            val used = (
                layout.homeApps.filter { it.componentKey in installed }.map { it.page } +
                    layout.folders.filter { f -> f.appKeys.any { it in installed } }.map { it.page } +
                    layout.widgets.map { it.page }
                ).distinct().sorted()
            val newIndex = used.withIndex().associate { it.value to it.index }
            layout.copy(
                pageCount = used.size.coerceAtLeast(1),
                homeApps = layout.homeApps.mapNotNull { slot ->
                    newIndex[slot.page]?.let { slot.copy(page = it) }
                },
                folders = layout.folders.mapNotNull { folder ->
                    newIndex[folder.page]?.let { folder.copy(page = it) }
                },
                widgets = layout.widgets.mapNotNull { widget ->
                    newIndex[widget.page]?.let { widget.copy(page = it) }
                }
            )
        }
    }

    fun removeFromDock(componentKey: String) {
        updateLayout { layout -> layout.copy(dockApps = layout.dockApps.filterNot { it == componentKey }) }
    }

    fun pinAppToDock(componentKey: String) {
        val maxDock = _uiState.value.settings.dockCount
        val installed = _uiState.value.allApps.map { it.componentKey }.toSet()
        updateLayout { layout ->
            if (componentKey in layout.dockApps) return@updateLayout layout
            val dock = layout.dockApps.filter { it in installed }
            val updatedDock = if (dock.size >= maxDock) {
                dock.take(maxDock - 1) + componentKey
            } else {
                dock + componentKey
            }
            layout.copy(dockApps = updatedDock)
        }
    }

    fun createFolderWithApp(componentKey: String, folderName: String = "Folder") {
        updateLayout { layout ->
            val existingSlot = layout.homeApps.firstOrNull { it.componentKey == componentKey }
            val page = existingSlot?.page ?: 0
            val position = existingSlot?.position ?: 0
            val newFolder = FolderData(
                id = UUID.randomUUID().toString(),
                name = folderName.ifBlank { "Folder" },
                page = page,
                position = position,
                appKeys = listOf(componentKey)
            )
            layout.copy(
                homeApps = layout.homeApps.filterNot { it.componentKey == componentKey },
                folders = layout.folders + newFolder
            )
        }
    }

    fun addAppToFolder(folderId: String, componentKey: String) {
        updateLayout { layout ->
            val updatedFolders = layout.folders.map { folder ->
                if (folder.id == folderId && componentKey !in folder.appKeys) {
                    folder.copy(appKeys = folder.appKeys + componentKey)
                } else {
                    folder
                }
            }
            layout.copy(
                homeApps = layout.homeApps.filterNot { it.componentKey == componentKey },
                folders = updatedFolders
            )
        }
    }

    fun removeAppFromFolder(folderId: String, componentKey: String) {
        updateLayout { layout ->
            val folder = layout.folders.firstOrNull { it.id == folderId } ?: return@updateLayout layout
            val remainingApps = folder.appKeys.filterNot { it == componentKey }
            val updatedFolders = if (remainingApps.isEmpty()) {
                layout.folders.filterNot { it.id == folderId }
            } else {
                layout.folders.map { if (it.id == folderId) it.copy(appKeys = remainingApps) else it }
            }
            val nextPos = (layout.homeApps.filter { it.page == folder.page }.maxOfOrNull { it.position } ?: -1) + 1
            layout.copy(
                folders = updatedFolders,
                homeApps = layout.homeApps + HomeAppSlot(componentKey, folder.page, nextPos)
            )
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        val clean = newName.trim().ifBlank { "Folder" }
        updateLayout { layout ->
            layout.copy(
                folders = layout.folders.map { if (it.id == folderId) it.copy(name = clean) else it }
            )
        }
    }

    fun ungroupFolder(folderId: String) {
        updateLayout { layout ->
            val folder = layout.folders.firstOrNull { it.id == folderId } ?: return@updateLayout layout
            var nextPos = (layout.homeApps.filter { it.page == folder.page }.maxOfOrNull { it.position } ?: -1) + 1
            val restored = folder.appKeys.map { key ->
                HomeAppSlot(key, folder.page, nextPos++)
            }
            layout.copy(
                folders = layout.folders.filterNot { it.id == folderId },
                homeApps = layout.homeApps + restored
            )
        }
    }

    fun addPage() {
        updateLayout { layout ->
            layout.copy(pageCount = (layout.pageCount + 1).coerceAtMost(6))
        }
    }

    // ---- Widget Actions ----

    fun addWidget(widget: WidgetData) {
        updateLayout { layout ->
            layout.copy(
                widgets = layout.widgets + widget,
                pageCount = maxOf(layout.pageCount, widget.page + 1)
            )
        }
    }

    fun resizeWidget(widgetId: String, colSpan: Int, rowSpan: Int) {
        val settings = _uiState.value.settings
        updateLayout { layout ->
            layout.copy(
                widgets = layout.widgets.map { widget ->
                    if (widget.id == widgetId) {
                        widget.copy(
                            colSpan = colSpan.coerceIn(1, settings.gridColumns),
                            rowSpan = rowSpan.coerceIn(1, (settings.gridRows - 1).coerceAtLeast(2))
                        )
                    } else {
                        widget
                    }
                }
            )
        }
    }

    fun removeWidget(widgetId: String) {
        updateLayout { layout ->
            layout.copy(widgets = layout.widgets.filterNot { it.id == widgetId })
        }
    }

    // ---- Wallpaper Rotation Actions ----

    fun addRotationWallpapers(newUris: List<String>) {
        if (newUris.isEmpty()) return
        val current = _uiState.value.settings.wallpaperRotationUris
        val merged = (current + newUris).distinct().take(20)
        viewModelScope.launch {
            prefsRepository.updateRotationGallery(merged, switchToRotation = true)
        }
    }

    fun removeRotationWallpaper(uri: String) {
        val updated = _uiState.value.settings.wallpaperRotationUris.filterNot { it == uri }
        viewModelScope.launch {
            prefsRepository.updateRotationGallery(updated, switchToRotation = updated.isNotEmpty())
        }
    }

    fun setWallpaperRotationInterval(interval: WallpaperRotationInterval) {
        viewModelScope.launch {
            prefsRepository.setWallpaperRotationInterval(interval)
        }
    }

    fun rotateWallpaperNow() {
        val settings = _uiState.value.settings
        val uris = settings.wallpaperRotationUris
        if (uris.isEmpty()) return
        val nextIdx = (settings.wallpaperRotationIndex + 1) % uris.size
        viewModelScope.launch {
            prefsRepository.setWallpaperRotationState(nextIdx, System.currentTimeMillis())
        }
    }

    fun setActiveRotationIndex(index: Int) {
        val uris = _uiState.value.settings.wallpaperRotationUris
        if (uris.isEmpty()) return
        val safeIdx = index.coerceIn(0, uris.lastIndex)
        viewModelScope.launch {
            prefsRepository.setWallpaperRotationState(safeIdx, System.currentTimeMillis())
        }
    }

    fun clearRotationWallpapers() {
        viewModelScope.launch {
            prefsRepository.updateRotationGallery(emptyList(), switchToRotation = false)
        }
    }

    // ---- Glass Notification Actions ----

    fun openNotification(notification: LauncherNotification) {
        val launched = notification.contentIntent
            ?.let { appRepository.sendNotificationIntent(it) } == true
        if (!launched) {
            _uiState.value.allApps.firstOrNull { it.packageName == notification.packageName }?.let {
                launchApp(it)
            }
        }
        if (notification.isClearable) {
            AuraNotificationListenerService.dismissNotification(notification.key)
        } else {
            AuraNotificationListenerService.dismissBanner(notification.key)
        }
    }

    fun dismissNotification(key: String) {
        AuraNotificationListenerService.dismissNotification(key)
    }

    fun clearAllNotifications() {
        AuraNotificationListenerService.clearAll()
    }

    fun dismissBanner(key: String) {
        AuraNotificationListenerService.dismissBanner(key)
    }

    // ---- Search Actions ----

    fun updateSearchQuery(query: String) {
        val calc = CalculatorEvaluator.evaluate(query)
        _uiState.update { it.copy(searchQuery = query, calculatorResult = calc) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isBlank()) {
                _uiState.update {
                    it.copy(
                        contactResults = emptyList(),
                        settingResults = emptyList(),
                        calculatorResult = null
                    )
                }
                return@launch
            }
            val settingMatches = searchRepository.searchSettings(query)
            _uiState.update { it.copy(settingResults = settingMatches) }
            delay(100)
            val contactMatches = searchRepository.searchContacts(query)
            _uiState.update {
                it.copy(
                    contactResults = contactMatches,
                    hasContactsPermission = searchRepository.hasContactsPermission()
                )
            }
        }
    }

    fun onContactsPermissionChanged() {
        val granted = searchRepository.hasContactsPermission()
        _uiState.update { it.copy(hasContactsPermission = granted) }
        if (granted && _uiState.value.searchQuery.isNotBlank()) {
            updateSearchQuery(_uiState.value.searchQuery)
        }
    }

    fun openContact(contact: SearchItem.ContactItem) = searchRepository.openContact(contact)
    fun openSettingShortcut(shortcut: SearchItem.SettingShortcut) = searchRepository.openSettingShortcut(shortcut)
    fun openWebSearch(query: String) = searchRepository.openWebSearch(query)

    // ---- Hidden Apps & PIN Security ----

    fun hideApp(componentKey: String) {
        viewModelScope.launch {
            prefsRepository.setHiddenApp(componentKey, true)
            removeAppFromHome(componentKey)
        }
    }

    fun unhideApp(componentKey: String) {
        viewModelScope.launch {
            prefsRepository.setHiddenApp(componentKey, false)
        }
    }

    fun createOrUpdatePin(pin: String) {
        viewModelScope.launch {
            val salt = securityHelper.generateSalt()
            val hash = securityHelper.hashPin(pin, salt)
            prefsRepository.setPin(hash, salt)
        }
    }

    fun verifyPin(pin: String): Boolean {
        val settings = _uiState.value.settings
        val hash = settings.pinHash ?: return true
        val salt = settings.pinSalt ?: return true
        return securityHelper.verifyPin(pin, hash, salt)
    }

    fun removePin() {
        viewModelScope.launch { prefsRepository.setPin(null, null) }
    }

    // ---- Settings Mutators ----

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { prefsRepository.setDynamicColor(enabled) }
    fun setGridSize(columns: Int, rows: Int) = viewModelScope.launch { prefsRepository.setGridSize(columns, rows) }
    fun setDockCount(count: Int) = viewModelScope.launch { prefsRepository.setDockCount(count) }
    fun setShowIconLabels(show: Boolean) = viewModelScope.launch { prefsRepository.setShowIconLabels(show) }
    fun setShowNotificationBadges(show: Boolean) = viewModelScope.launch { prefsRepository.setShowNotificationBadges(show) }
    fun setPerformanceMode(enabled: Boolean) = viewModelScope.launch { prefsRepository.setPerformanceMode(enabled) }
    fun setDrawerViewMode(mode: DrawerViewMode) = viewModelScope.launch { prefsRepository.setDrawerViewMode(mode) }
    fun setIconPack(packageName: String?) = viewModelScope.launch { prefsRepository.setIconPack(packageName) }
    fun setWallpaper(source: WallpaperSource, customUri: String? = null) =
        viewModelScope.launch { prefsRepository.setWallpaper(source, customUri) }
    fun setWallpaperBlur(blurDp: Float) = viewModelScope.launch { prefsRepository.setWallpaperBlur(blurDp) }
    fun setWallpaperDim(dimAlpha: Float) = viewModelScope.launch { prefsRepository.setWallpaperDim(dimAlpha) }
    fun setBreathingParallax(enabled: Boolean) = viewModelScope.launch { prefsRepository.setBreathingParallax(enabled) }
    fun setSwipeDownNotifications(enabled: Boolean) =
        viewModelScope.launch { prefsRepository.setSwipeDownNotifications(enabled) }
    fun setSwipeDownAction(action: SwipeDownAction) =
        viewModelScope.launch { prefsRepository.setSwipeDownAction(action) }
    fun setDockSwipeApp(dockKey: String, appKey: String?) =
        viewModelScope.launch { prefsRepository.setDockSwipeApp(dockKey, appKey) }
    fun setDoubleTapLock(enabled: Boolean) = viewModelScope.launch { prefsRepository.setDoubleTapLock(enabled) }
    fun setSwipeUpDrawer(enabled: Boolean) = viewModelScope.launch { prefsRepository.setSwipeUpDrawer(enabled) }

    // ---- System Gesture Helpers ----

    @SuppressLint("WrongConstant", "PrivateApi")
    fun expandNotificationShade(context: Context) {
        if (AuraAccessibilityService.expandNotifications()) return
        runCatching {
            val statusBarService = context.getSystemService("statusbar") ?: return
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            val expand = statusBarManager.getMethod("expandNotificationsPanel")
            expand.invoke(statusBarService)
        }
    }

    fun lockScreen(): Boolean = AuraAccessibilityService.lockScreen()
}
