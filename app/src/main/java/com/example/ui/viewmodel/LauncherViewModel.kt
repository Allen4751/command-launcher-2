package com.example.ui.viewmodel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppRepository
import com.example.data.IconPackManager
import com.example.data.LauncherPreferencesRepository
import com.example.data.SearchRepository
import com.example.data.SecurityHelper
import com.example.domain.AppInfo
import com.example.domain.DrawerViewMode
import com.example.domain.FolderData
import com.example.domain.HomeAppSlot
import com.example.domain.HomeLayoutState
import com.example.domain.IconPackInfo
import com.example.domain.LauncherSettings
import com.example.domain.SearchItem
import com.example.domain.ThemeMode
import com.example.domain.WallpaperSource
import com.example.domain.WidgetData
import com.example.domain.WidgetProviderOption
import com.example.service.AuraAccessibilityService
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
    val hiddenAppInfos: List<AppInfo> = emptyList(),
    val homeLayout: HomeLayoutState = HomeLayoutState(),
    val settings: LauncherSettings = LauncherSettings(),
    val iconPacks: List<IconPackInfo> = emptyList(),
    val iconPackVersion: Int = 0,
    val availableWidgets: List<WidgetProviderOption> = emptyList(),
    val searchQuery: String = "",
    val contactResults: List<SearchItem.ContactItem> = emptyList(),
    val settingResults: List<SearchItem.SettingShortcut> = emptyList(),
    val hasContactsPermission: Boolean = false,
    val isDefaultLauncher: Boolean = false
)

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val prefsRepository: LauncherPreferencesRepository,
    private val iconPackManager: IconPackManager,
    private val searchRepository: SearchRepository,
    private val securityHelper: SecurityHelper
) : ViewModel() {

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private val _allAppsFlow = MutableStateFlow<List<AppInfo>>(emptyList())
    private var searchJob: Job? = null

    init {
        observePreferencesAndApps()
        observePackageChanges()
        observeIconPackChanges()
        refreshApps()
        refreshIconPacks()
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
                        hiddenAppInfos = hiddenApps,
                        settings = settings,
                        homeLayout = effectiveLayout,
                        hasContactsPermission = searchRepository.hasContactsPermission(),
                        isDefaultLauncher = appRepository.isDefaultLauncher()
                    )
                }
            }
        }
    }

    private fun observePackageChanges() {
        viewModelScope.launch {
            appRepository.observePackageChanges().collect {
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
                    appRepository.clearIconCache()
                    _uiState.update { it.copy(iconPackVersion = it.iconPackVersion + 1) }
                }
        }
    }

    fun refreshApps() {
        viewModelScope.launch {
            val apps = appRepository.loadInstalledApps()
            _allAppsFlow.value = apps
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

    suspend fun loadIconBitmap(app: AppInfo): Bitmap? {
        return appRepository.getAppIconBitmap(app, _uiState.value.settings.iconPackPackage)
    }

    fun launchApp(app: AppInfo) {
        appRepository.launchApp(app)
    }

    fun openAppInfo(packageName: String) {
        appRepository.openAppInfo(packageName)
    }

    fun uninstallApp(packageName: String) {
        appRepository.requestUninstall(packageName)
    }

    /**
     * Generates a clean, balanced first-run layout inspired by iOS:
     * picks up to `dockCount` apps for the frosted dock and distributes the rest
     * neatly across 2 home pages with breathing room.
     */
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
        // Leave top visual breathing room on page 0 when there are plenty of apps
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

    fun addAppToHome(componentKey: String, page: Int = 0) {
        updateLayout { layout ->
            if (layout.homeApps.any { it.componentKey == componentKey }) return@updateLayout layout
            val nextPos = (layout.homeApps.filter { it.page == page }.maxOfOrNull { it.position } ?: -1) + 1
            layout.copy(
                homeApps = layout.homeApps + HomeAppSlot(componentKey, page, nextPos),
                pageCount = maxOf(layout.pageCount, page + 1)
            )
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

    fun pinAppToDock(componentKey: String) {
        val maxDock = _uiState.value.settings.dockCount
        updateLayout { layout ->
            if (componentKey in layout.dockApps) return@updateLayout layout
            val updatedDock = if (layout.dockApps.size >= maxDock) {
                layout.dockApps.dropLast(1) + componentKey
            } else {
                layout.dockApps + componentKey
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

    // ---- Search Actions ----

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isBlank()) {
                _uiState.update { it.copy(contactResults = emptyList(), settingResults = emptyList()) }
                return@launch
            }
            val settingMatches = searchRepository.searchSettings(query)
            _uiState.update { it.copy(settingResults = settingMatches) }
            delay(120)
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

    fun openContact(contact: SearchItem.ContactItem) {
        searchRepository.openContact(contact)
    }

    fun openSettingShortcut(shortcut: SearchItem.SettingShortcut) {
        searchRepository.openSettingShortcut(shortcut)
    }

    fun openWebSearch(query: String) {
        searchRepository.openWebSearch(query)
    }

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
    fun setDrawerViewMode(mode: DrawerViewMode) = viewModelScope.launch { prefsRepository.setDrawerViewMode(mode) }
    fun setIconPack(packageName: String?) = viewModelScope.launch { prefsRepository.setIconPack(packageName) }
    fun setWallpaper(source: WallpaperSource, customUri: String? = null) =
        viewModelScope.launch { prefsRepository.setWallpaper(source, customUri) }
    fun setWallpaperBlur(blurDp: Float) = viewModelScope.launch { prefsRepository.setWallpaperBlur(blurDp) }
    fun setWallpaperDim(dimAlpha: Float) = viewModelScope.launch { prefsRepository.setWallpaperDim(dimAlpha) }
    fun setBreathingParallax(enabled: Boolean) = viewModelScope.launch { prefsRepository.setBreathingParallax(enabled) }
    fun setSwipeDownNotifications(enabled: Boolean) =
        viewModelScope.launch { prefsRepository.setSwipeDownNotifications(enabled) }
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

    fun lockScreen(): Boolean {
        return AuraAccessibilityService.lockScreen()
    }
}
