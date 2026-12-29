package com.example.ui.home

import com.example.ui.components.SquircleIconImage
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.produceState
import com.example.ui.theme.usesLightWallpaperText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import android.graphics.Bitmap
import android.view.View
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import com.example.domain.WidgetData
import com.example.domain.HomeLayoutState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppInfo
import com.example.domain.FolderData
import com.example.ui.components.AppIconTile
import com.example.ui.components.PageIndicator
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass
import com.example.ui.viewmodel.LauncherUiState
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface GridEntry {
    val sortPos: Int
    val id: String

    data class AppEntry(val app: AppInfo, override val sortPos: Int) : GridEntry {
        override val id: String get() = app.componentKey
    }

    data class FolderEntry(val folder: FolderData, override val sortPos: Int) : GridEntry {
        override val id: String get() = folder.id
    }
}

/**
 * Primary home screen experience:
 * - Minimalist date header + Glass Notifications pill + quick Settings trigger
 * - Swipeable multi-page grid of squircle icons (with unread badges), folders, and AppWidgets
 * - Floating frosted Search pill (tap or swipe up for App Drawer)
 * - Fixed frosted-glass Dock with 4–5 apps
 * - Empty space gestures: swipe down (Glass Notifications or System Shade), swipe up (drawer),
 *   double-tap (lock), long-press (Widgets / Theme / Launcher Settings / Wallpaper / Notifications)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    uiState: LauncherUiState,
    appWidgetHost: android.appwidget.AppWidgetHost?,
    isEditingLayout: Boolean,
    isOverlayActive: Boolean = false,
    onToggleEditLayout: (Boolean) -> Unit,
    getCachedIcon: (AppInfo) -> Bitmap?,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onLaunchApp: (AppInfo, View?) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onOpenFolder: (FolderData) -> Unit,
    onLongPressEmptySpace: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwipeDown: () -> Unit,
    onDoubleTapEmptySpace: () -> Unit,
    onAddPage: () -> Unit,
    onResizeWidget: (String, Int, Int) -> Unit,
    onRemoveWidget: (String) -> Unit,
    onPagerFractionChanged: (Float) -> Unit,
    onPageChanged: (Int) -> Unit,
    onMoveItem: (id: String, targetId: String?, page: Int) -> Unit,
    onGroupItems: (appKey: String, targetId: String) -> Unit,
    onMoveToDock: (appKey: String, targetKey: String?) -> Unit,
    onMoveFromDock: (appKey: String, targetId: String?, page: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalAuraGlass.current
    // Text that sits directly on the wallpaper is coloured for the wallpaper, not the theme.
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val lightText = usesLightWallpaperText(
        uiState.settings.wallpaperSource, darkTheme, uiState.settings.wallpaperDimAlpha
    )
    val wallpaperGlass = remember(glass, lightText) {
        glass.copy(
            iconLabelText = if (lightText) Color(0xFFF8FAFC) else Color(0xFF0F172A),
            iconLabelShadow = if (lightText) Color(0xCC000000) else Color(0xB3FFFFFF)
        )
    }
    // Short windows: landscape phones and split screen.
    val configuration = LocalConfiguration.current
    val compact = configuration.screenHeightDp < 500
    val fontScale = LocalDensity.current.fontScale
    val scope = rememberCoroutineScope()
    val layout = uiState.homeLayout
    val settings = uiState.settings
    val pageCount = layout.pageCount.coerceAtLeast(1)

    // Pages shown can exceed saved pages: whatever doesn't fit on one flows onto the next.
    var displayPageCount by remember { mutableIntStateOf(pageCount) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { displayPageCount })
    val appsByKey = remember(uiState.visibleApps) {
        uiState.visibleApps.associateBy { it.componentKey }
    }
    val dockApps = remember(layout.dockApps, appsByKey, settings.dockCount) {
        layout.dockApps.mapNotNull { appsByKey[it] }.take(settings.dockCount)
    }
    val activeNotifCount = uiState.activeNotifications.size

    LaunchedEffect(pagerState) {
        androidx.compose.runtime.snapshotFlow { pagerState.currentPage }.collect { onPageChanged(it) }
    }

    LaunchedEffect(pagerState, displayPageCount) {
        androidx.compose.runtime.snapshotFlow {
            if (displayPageCount <= 1) 0.5f
            else ((pagerState.currentPage + pagerState.currentPageOffsetFraction) / (displayPageCount - 1f))
                .coerceIn(0f, 1f)
        }.collect { fraction ->
            onPagerFractionChanged(fraction)
        }
    }

    // A launcher stays alive for days, so keep re-reading the date.
    val todayFormatted by produceState(initialValue = formatToday()) {
        while (true) {
            kotlinx.coroutines.delay(20_000L)
            value = formatToday()
        }
    }

    val accumulatedVerticalDrag = remember { mutableFloatStateOf(0f) }

    // Edit mode: drag icons, folders and widgets; drop at a screen edge to change page, or in the dock.
    val itemBounds = remember { HashMap<String, Rect>() }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var ghostCenter by remember { mutableStateOf(Offset.Zero) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var gridPages by remember { mutableStateOf<List<HomePage>>(emptyList()) }
    var gridWidthPx by remember { mutableFloatStateOf(0f) }
    val edgePx = with(LocalDensity.current) { 36.dp.toPx() }
    val dockKeys = dockApps.map { it.componentKey }

    fun drop(id: String, isWidget: Boolean, point: Offset) {
        val fromDock = id.startsWith(DOCK_PREFIX)
        val key = id.removePrefix(DOCK_PREFIX)
        val isApp = !isWidget && key in appsByKey
        val current = pagerState.currentPage
        fun idsOn(index: Int): List<String> {
            val page = gridPages.getOrNull(index) ?: return emptyList()
            return if (isWidget) page.widgetRows.flatMap { row -> row.widgets.map { it.id } }
            else page.entries.map { it.id }
        }
        if (isApp && itemBounds[DOCK_AREA]?.contains(point) == true) {
            val target = dockKeys.firstOrNull { it != key && itemBounds[DOCK_PREFIX + it]?.contains(point) == true }
            // Dropping a dock icon back on itself changes nothing.
            if (!fromDock || target != null) onMoveToDock(key, target)
            return
        }
        fun move(target: String?, page: Int) {
            if (fromDock) onMoveFromDock(key, target, page) else onMoveItem(key, target, page)
        }
        val over = idsOn(current).firstOrNull { it != key && itemBounds[it]?.contains(point) == true }
        when {
            point.x < edgePx && current > 0 -> {
                move(idsOn(current - 1).lastOrNull(), current - 1)
                scope.launch { pagerState.animateScrollToPage(current - 1) }
            }
            point.x > gridWidthPx - edgePx -> {
                move(idsOn(current + 1).firstOrNull(), current + 1)
                scope.launch {
                    kotlinx.coroutines.delay(250L)
                    pagerState.animateScrollToPage((current + 1).coerceAtMost(pagerState.pageCount - 1))
                }
            }
            over != null -> {
                val bounds = itemBounds[over]
                // Middle of the target groups into a folder; its sides reorder.
                if (isApp && !fromDock && bounds != null &&
                    bounds.deflate(bounds.width * 0.28f).contains(point)
                ) {
                    onGroupItems(key, over)
                } else {
                    move(over, current)
                }
            }
            fromDock -> move(null, current)
        }
    }

    val latestDrop = remember { arrayOfNulls<(String, Boolean, Offset) -> Unit>(1) }
    latestDrop[0] = { id, isWidget, point -> drop(id, isWidget, point) }

    // App icons travel as a floating copy (so nothing clips them); folders and widgets move in place.
    fun draggable(id: String, isWidget: Boolean): Modifier {
        if (!isEditingLayout) return Modifier
        val isApp = id.removePrefix(DOCK_PREFIX) in appsByKey
        return Modifier
            .zIndex(if (dragId == id) 1f else 0f)
            .onGloballyPositioned { itemBounds[id] = it.boundsInRoot() }
            .pointerInput(id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // Icons must not launch in edit mode; widgets keep their resize buttons tappable.
                    if (!isWidget) down.consume()
                    var total = Offset.Zero
                    var dragging = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                .firstOrNull { it.id == down.id } ?: break
                            total += change.positionChange()
                            val origin = itemBounds[id]?.topLeft ?: Offset.Zero
                            if (!dragging && total.getDistance() > viewConfiguration.touchSlop) {
                                dragging = true
                                dragId = id
                            }
                            if (dragging || !isWidget) change.consume()
                            if (dragging) {
                                dragOffset = total
                                ghostCenter = origin + down.position + total
                            }
                            if (!change.pressed) {
                                if (dragging) latestDrop[0]?.invoke(id, isWidget, origin + down.position + total)
                                break
                            }
                        }
                    } finally {
                        dragId = null
                        dragOffset = Offset.Zero
                    }
                }
            }
            .graphicsLayer {
                if (dragId == id) {
                    if (isApp) {
                        alpha = 0f
                    } else {
                        translationX = dragOffset.x
                        translationY = dragOffset.y
                        scaleX = 1.08f
                        scaleY = 1.08f
                    }
                }
            }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { rootOrigin = it.positionInRoot() }
            .fillMaxSize()
            .then(
                if (!isOverlayActive) {
                    Modifier
                        .pointerInput(settings.doubleTapLock) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (settings.doubleTapLock) onDoubleTapEmptySpace()
                                },
                                onLongPress = { onLongPressEmptySpace() }
                            )
                        }
                        .pointerInput(settings.swipeUpDrawer, settings.swipeDownNotifications) {
                            detectVerticalDragGestures(
                                onDragStart = { accumulatedVerticalDrag.floatValue = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    accumulatedVerticalDrag.floatValue += dragAmount
                                },
                                onDragEnd = {
                                    val delta = accumulatedVerticalDrag.floatValue
                                    when {
                                        delta < -100f && settings.swipeUpDrawer -> onOpenDrawer()
                                        delta > 100f && settings.swipeDownNotifications -> onSwipeDown()
                                    }
                                    accumulatedVerticalDrag.floatValue = 0f
                                }
                            )
                        }
                } else {
                    Modifier
                }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimalist header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = if (compact) 0.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = todayFormatted,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = wallpaperGlass.iconLabelText
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AnimatedVisibility(visible = isEditingLayout, enter = fadeIn(), exit = fadeOut()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = onAddPage,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("add_page_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Add page",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Page", style = MaterialTheme.typography.labelMedium)
                            }
                            FilledTonalButton(
                                onClick = { onToggleEditLayout(false) },
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("done_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.action_done), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (!isEditingLayout) {
                        Row(
                            modifier = Modifier
                                .frostedGlass(
                                    shape = CircleShape,
                                    fillColor = glass.dockFill.copy(alpha = 0.65f),
                                    borderColor = glass.borderHighlight.copy(alpha = 0.65f),
                                    elevation = 2.dp,
                                    sheenAlpha = 0.1f
                                )
                                .clickable(onClick = onOpenNotifications)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("home_notifications_pill"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = stringResource(R.string.notifications_title),
                                tint = glass.iconLabelText,
                                modifier = Modifier.size(16.dp)
                            )
                            if (activeNotifCount > 0) {
                                Text(
                                    text = if (activeNotifCount > 99) "99+" else activeNotifCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = glass.accentBlue
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.settings_title),
                                tint = wallpaperGlass.iconLabelText,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // Swipeable home grid pages
            CompositionLocalProvider(LocalAuraGlass provides wallpaperGlass) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // Every row has a fixed height, so nothing is ever cut off.
                val available = (maxHeight - 12.dp).coerceAtLeast(1.dp)
                val labelHeight = if (settings.showIconLabels) (6 + 18 * fontScale).dp else 0.dp
                val baseCols = settings.gridColumns.coerceIn(4, 5)
                // Wide, short screens get twice the columns and however many rows fit.
                val cols = if (compact && maxWidth > maxHeight) baseCols * 2 else baseCols
                val rows = if (compact) {
                    (available / (48.dp + labelHeight)).toInt().coerceIn(1, 4)
                } else {
                    val wanted = settings.gridRows.coerceIn(5, 7)
                    minOf(wanted, (available / (44.dp + labelHeight)).toInt().coerceAtLeast(1))
                }
                val cellHeight = available / rows
                val baseIcon = if (baseCols >= 5) 50.dp else 58.dp
                val tileIcon = minOf(
                    baseIcon,
                    cellHeight - labelHeight - 10.dp,
                    minOf(maxWidth - 32.dp, 560.dp) / cols - 14.dp
                ).coerceAtLeast(34.dp)

                val pages = remember(layout, appsByKey, rows, cols, settings.gridColumns) {
                    paginateHome(layout, appsByKey, rows, cols, settings.gridColumns)
                }
                SideEffect { displayPageCount = pages.size }

                val screenWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
                SideEffect {
                    gridPages = pages
                    gridWidthPx = screenWidthPx
                }

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("home_pager")
                ) { pageIndex ->
                    val page = pages.getOrNull(pageIndex) ?: return@HorizontalPager
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        page.widgetRows.forEach { group ->
                            Row(
                                modifier = Modifier
                                    .widthIn(max = if (compact) 900.dp else 560.dp)
                                    .fillMaxWidth()
                                    .height(cellHeight * group.rows)
                                    .zIndex(if (group.widgets.any { it.id == dragId }) 1f else 0f)
                            ) {
                                group.widgets.forEach { widget ->
                                    key(widget.id) {
                                        HostedWidgetCard(
                                            widget = widget,
                                            appWidgetHost = appWidgetHost,
                                            isEditing = isEditingLayout,
                                            maxCols = settings.gridColumns,
                                            maxRows = (settings.gridRows - 2).coerceAtLeast(2),
                                            onResize = { c, r -> onResizeWidget(widget.id, c, r) },
                                            onRemove = { onRemoveWidget(widget.id) },
                                            onLongPress = { onToggleEditLayout(true) },
                                            modifier = Modifier
                                                .weight(widgetSpan(widget, settings.gridColumns).toFloat())
                                                .fillMaxHeight()
                                                .padding(3.dp)
                                                .then(draggable(widget.id, isWidget = true))
                                        )
                                    }
                                }
                                val spare = settings.gridColumns -
                                    group.widgets.sumOf { widgetSpan(it, settings.gridColumns) }
                                if (spare > 0) Spacer(modifier = Modifier.weight(spare.toFloat()))
                            }
                        }

                        if (page.entries.isEmpty() && page.widgetRows.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = if (compact) 16.dp else 120.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.home_empty_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = wallpaperGlass.iconLabelText.copy(alpha = 0.72f)
                                )
                            }
                        }
                        page.entries.chunked(cols).forEach { rowItems ->
                            Row(
                                modifier = Modifier
                                    .widthIn(max = if (compact) 900.dp else 560.dp)
                                    .fillMaxWidth()
                                    .height(cellHeight)
                                    .zIndex(if (rowItems.any { it.id == dragId }) 1f else 0f),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                rowItems.forEach { entry ->
                                    key(entry.id) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .then(draggable(entry.id, isWidget = false))
                                    ) {
                                    when (entry) {
                                        is GridEntry.AppEntry -> {
                                            AppIconTile(
                                                app = entry.app,
                                                iconPackVersion = uiState.iconPackVersion,
                                                cachedBitmap = getCachedIcon(entry.app),
                                                loadIcon = loadIcon,
                                                badgeCount = if (settings.showNotificationBadges) {
                                                    uiState.notificationBadgeCounts[entry.app.packageName] ?: 0
                                                } else 0,
                                                showLabel = settings.showIconLabels,
                                                iconSize = tileIcon,
                                                onClick = { onLaunchApp(entry.app, null) },
                                                onLaunchWithView = { view -> onLaunchApp(entry.app, view) },
                                                onLongClick = { onLongPressApp(entry.app) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("home_app_${entry.app.packageName}")
                                            )
                                        }
                                        is GridEntry.FolderEntry -> {
                                            FolderTile(
                                                folder = entry.folder,
                                                appsByKey = appsByKey,
                                                iconPackVersion = uiState.iconPackVersion,
                                                getCachedIcon = getCachedIcon,
                                                loadIcon = loadIcon,
                                                showLabel = settings.showIconLabels,
                                                iconSize = tileIcon,
                                                onClick = { onOpenFolder(entry.folder) },
                                                onLongClick = { onOpenFolder(entry.folder) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("home_folder_${entry.folder.id}")
                                            )
                                        }
                                    }
                                    }
                                    }
                                }
                                repeat(cols - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
            }

            // Page dots + Search pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                PageIndicator(
                    pageCount = displayPageCount,
                    currentPage = pagerState.currentPage,
                    onPageSelected = { index ->
                        scope.launch { pagerState.animateScrollToPage(index) }
                    }
                )
                if (!compact) {
                Row(
                    modifier = Modifier
                        .frostedGlass(
                            shape = CircleShape,
                            fillColor = glass.dockFill.copy(alpha = 0.72f),
                            borderColor = glass.borderHighlight,
                            elevation = 4.dp,
                            sheenAlpha = 0.14f
                        )
                        .clickable(onClick = onOpenDrawer)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                        .testTag("home_search_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.dock_open_drawer),
                        tint = glass.iconLabelText.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Search",
                        style = MaterialTheme.typography.labelLarge,
                        color = glass.iconLabelText.copy(alpha = 0.85f)
                    )
                }
                }
            }

            val dockModifiers = dockApps.associate {
                it.componentKey to draggable(DOCK_PREFIX + it.componentKey, isWidget = false)
            }
            DockBar(
                compact = compact,
                dockApps = dockApps,
                badgeCounts = uiState.notificationBadgeCounts,
                showBadges = settings.showNotificationBadges,
                iconPackVersion = uiState.iconPackVersion,
                getCachedIcon = getCachedIcon,
                loadIcon = loadIcon,
                onLaunchApp = onLaunchApp,
                onLongPressApp = onLongPressApp,
                itemModifier = { dockModifiers[it.componentKey] ?: Modifier },
                modifier = Modifier
                    .zIndex(if (dragId?.startsWith(DOCK_PREFIX) == true) 1f else 0f)
                    .onGloballyPositioned { itemBounds[DOCK_AREA] = it.boundsInRoot() }
            )
        }

        val dragged = dragId?.let { appsByKey[it.removePrefix(DOCK_PREFIX)] }
        if (dragged != null) {
            val half = with(LocalDensity.current) { 32.dp.toPx() }
            SquircleIconImage(
                bitmap = getCachedIcon(dragged),
                label = dragged.label,
                iconSize = 64.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (ghostCenter.x - rootOrigin.x - half).toInt(),
                            (ghostCenter.y - rootOrigin.y - half).toInt()
                        )
                    }
            )
        }
    }
}

private const val DOCK_PREFIX = "dock:"
private const val DOCK_AREA = "dock-area"

private fun formatToday(): String =
    LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))

private class WidgetRow(val widgets: List<WidgetData>, val rows: Int)

private class HomePage(val widgetRows: List<WidgetRow>, val entries: List<GridEntry>)

private fun widgetSpan(widget: WidgetData, gridColumns: Int): Int =
    widget.colSpan.coerceIn((gridColumns + 1) / 2, gridColumns)

/** Splits saved pages into screenfuls: widgets first, side by side, then as many app rows as fit. */
private fun paginateHome(
    layout: HomeLayoutState,
    appsByKey: Map<String, AppInfo>,
    rows: Int,
    cols: Int,
    gridColumns: Int
): List<HomePage> {
    val pages = mutableListOf<HomePage>()
    val widgets = mutableListOf<WidgetData>()
    val entries = mutableListOf<GridEntry>()
    val savedPages = layout.pageCount.coerceAtLeast(1)
    var index = 0
    while (index < savedPages || widgets.isNotEmpty() || entries.isNotEmpty()) {
        if (index < savedPages) {
            widgets += layout.widgets.filter { it.page == index }
            val apps = layout.homeApps.filter { it.page == index }.mapNotNull { slot ->
                appsByKey[slot.componentKey]?.let { GridEntry.AppEntry(it, slot.position) }
            }
            val folders = layout.folders
                .filter { folder -> folder.page == index && folder.appKeys.any { it in appsByKey } }
                .map { GridEntry.FolderEntry(it, it.position) }
            entries += (apps + folders).sortedBy { it.sortPos }
        }
        val widgetRows = mutableListOf<WidgetRow>()
        var usedRows = 0
        while (widgets.isNotEmpty()) {
            val group = mutableListOf<WidgetData>()
            var span = 0
            for (widget in widgets) {
                val next = widgetSpan(widget, gridColumns)
                if (span + next > gridColumns) break
                group += widget
                span += next
            }
            val height = group.maxOf { it.rowSpan }.coerceIn(1, (rows - 2).coerceAtLeast(1))
            if (usedRows + height > rows) break
            widgetRows += WidgetRow(group, height)
            usedRows += height
            repeat(group.size) { widgets.removeAt(0) }
        }
        val fit = entries.take((rows - usedRows) * cols)
        repeat(fit.size) { entries.removeAt(0) }
        pages += HomePage(widgetRows, fit)
        index++
    }
    return pages
}
