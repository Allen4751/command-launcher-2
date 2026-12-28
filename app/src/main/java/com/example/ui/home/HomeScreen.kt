package com.example.ui.home

import android.appwidget.AppWidgetHost
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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

    data class AppEntry(val app: AppInfo, override val sortPos: Int) : GridEntry
    data class FolderEntry(val folder: FolderData, override val sortPos: Int) : GridEntry
}

/**
 * Primary home screen experience:
 * - Subtle minimalist date header + quick settings button
 * - Swipeable multi-page grid of squircle icons, folders, and real AppWidgets
 * - Floating iOS-style frosted Search pill (tap or swipe up for App Drawer)
 * - Fixed frosted-glass Dock with 4–5 apps
 * - Empty space gestures: swipe down (notifications), swipe up (drawer), double-tap (lock), long-press (actions)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    uiState: LauncherUiState,
    appWidgetHost: AppWidgetHost?,
    isEditingLayout: Boolean,
    onToggleEditLayout: (Boolean) -> Unit,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onOpenFolder: (FolderData) -> Unit,
    onLongPressEmptySpace: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwipeDown: () -> Unit,
    onDoubleTapEmptySpace: () -> Unit,
    onAddPage: () -> Unit,
    onResizeWidget: (String, Int, Int) -> Unit,
    onRemoveWidget: (String) -> Unit,
    onPagerFractionChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalAuraGlass.current
    val scope = rememberCoroutineScope()
    val layout = uiState.homeLayout
    val settings = uiState.settings
    val pageCount = layout.pageCount.coerceAtLeast(1)

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pageCount })
    val appsByKey = remember(uiState.visibleApps) {
        uiState.visibleApps.associateBy { it.componentKey }
    }
    val dockApps = remember(layout.dockApps, appsByKey, settings.dockCount) {
        layout.dockApps.mapNotNull { appsByKey[it] }.take(settings.dockCount)
    }

    val scrollFraction by remember {
        derivedStateOf {
            if (pageCount <= 1) 0.5f
            else ((pagerState.currentPage + pagerState.currentPageOffsetFraction) / (pageCount - 1f))
                .coerceIn(0f, 1f)
        }
    }
    LaunchedEffect(scrollFraction) {
        onPagerFractionChanged(scrollFraction)
    }

    val todayFormatted = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))
    }

    var accumulatedVerticalDrag by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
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
                    onDragStart = { accumulatedVerticalDrag = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        accumulatedVerticalDrag += dragAmount
                    },
                    onDragEnd = {
                        when {
                            accumulatedVerticalDrag < -110f && settings.swipeUpDrawer -> onOpenDrawer()
                            accumulatedVerticalDrag > 110f && settings.swipeDownNotifications -> onSwipeDown()
                        }
                        accumulatedVerticalDrag = 0f
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Clean minimalist header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = todayFormatted,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = glass.iconLabelText
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.settings_title),
                                tint = glass.iconLabelText,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // Swipeable home grid pages
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("home_pager")
            ) { pageIndex ->
                val pageWidgets = remember(layout.widgets, pageIndex) {
                    layout.widgets.filter { it.page == pageIndex }
                }
                val entries = remember(layout.homeApps, layout.folders, appsByKey, pageIndex) {
                    val appEntries = layout.homeApps
                        .filter { it.page == pageIndex }
                        .mapNotNull { slot ->
                            appsByKey[slot.componentKey]?.let { GridEntry.AppEntry(it, slot.position) }
                        }
                    val folderEntries = layout.folders
                        .filter { it.page == pageIndex }
                        .map { GridEntry.FolderEntry(it, it.position) }
                    (appEntries + folderEntries).sortedBy { it.sortPos }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Hosted Android AppWidgets pinned to this page
                    pageWidgets.forEach { widget ->
                        val widthFraction = (widget.colSpan.toFloat() / settings.gridColumns.toFloat())
                            .coerceIn(0.5f, 1f)
                        HostedWidgetCard(
                            widget = widget,
                            appWidgetHost = appWidgetHost,
                            isEditing = isEditingLayout,
                            maxCols = settings.gridColumns,
                            maxRows = (settings.gridRows - 1).coerceAtLeast(2),
                            onResize = { cols, rows -> onResizeWidget(widget.id, cols, rows) },
                            onRemove = { onRemoveWidget(widget.id) },
                            modifier = Modifier
                                .fillMaxWidth(widthFraction)
                                .align(Alignment.Start)
                        )
                    }

                    // Clean configurable grid of icons & folders
                    val cols = settings.gridColumns.coerceIn(4, 5)
                    val rowsOfEntries = entries.chunked(cols)
                    if (rowsOfEntries.isEmpty() && pageWidgets.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.home_empty_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.iconLabelText.copy(alpha = 0.72f)
                            )
                        }
                    } else {
                        rowsOfEntries.forEach { rowItems ->
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 560.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                rowItems.forEach { entry ->
                                    when (entry) {
                                        is GridEntry.AppEntry -> {
                                            AppIconTile(
                                                app = entry.app,
                                                iconPackVersion = uiState.iconPackVersion,
                                                loadIcon = loadIcon,
                                                showLabel = settings.showIconLabels,
                                                iconSize = if (cols >= 5) 50.dp else 58.dp,
                                                onClick = { onLaunchApp(entry.app) },
                                                onLongClick = { onLongPressApp(entry.app) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("home_app_${entry.app.packageName}")
                                            )
                                        }
                                        is GridEntry.FolderEntry -> {
                                            FolderTile(
                                                folder = entry.folder,
                                                appsByKey = appsByKey,
                                                iconPackVersion = uiState.iconPackVersion,
                                                loadIcon = loadIcon,
                                                showLabel = settings.showIconLabels,
                                                onClick = { onOpenFolder(entry.folder) },
                                                onLongClick = { onOpenFolder(entry.folder) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("home_folder_${entry.folder.id}")
                                            )
                                        }
                                    }
                                }
                                repeat(cols - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Page dots + iOS-inspired floating Search / App Drawer pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                PageIndicator(
                    pageCount = pageCount,
                    currentPage = pagerState.currentPage,
                    onPageSelected = { index ->
                        scope.launch { pagerState.animateScrollToPage(index) }
                    }
                )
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

            // Fixed frosted-glass bottom dock
            DockBar(
                dockApps = dockApps,
                iconPackVersion = uiState.iconPackVersion,
                loadIcon = loadIcon,
                onLaunchApp = onLaunchApp,
                onLongPressApp = onLongPressApp
            )
        }
    }
}
