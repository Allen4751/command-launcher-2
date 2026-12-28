package com.example.ui.drawer

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppInfo
import com.example.domain.DrawerViewMode
import com.example.domain.SearchItem
import com.example.ui.components.AppIconTile
import com.example.ui.components.SquircleIconImage
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass
import com.example.ui.viewmodel.LauncherUiState
import kotlinx.coroutines.launch

/**
 * Full-screen frosted App Drawer sliding up with spring physics.
 * Features:
 * - Top frosted universal search bar (Apps + Contacts + Settings shortcuts + Web search)
 * - Switchable clean Grid view and Alphabetical List view with A-Z fast-scroll index
 * - Quick access to Hidden Apps (PIN-gated if configured)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppDrawerSheet(
    visible: Boolean,
    uiState: LauncherUiState,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleViewMode: (DrawerViewMode) -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onOpenContact: (SearchItem.ContactItem) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenSettingShortcut: (SearchItem.SettingShortcut) -> Unit,
    onOpenWebSearch: (String) -> Unit,
    onOpenHiddenApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = visible) {
        if (uiState.searchQuery.isNotBlank()) {
            onQueryChange("")
        } else {
            onDismiss()
        }
    }

    val glass = LocalAuraGlass.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val filteredApps = remember(uiState.visibleApps, uiState.searchQuery) {
        val q = uiState.searchQuery.trim().lowercase()
        if (q.isEmpty()) uiState.visibleApps
        else uiState.visibleApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    val groupedApps = remember(filteredApps) {
        filteredApps.groupBy { it.firstIndexChar }.toSortedMap()
    }
    val indexLetters = remember(groupedApps) { groupedApps.keys.toList() }

    val letterToListIndex = remember(groupedApps) {
        val map = mutableMapOf<Char, Int>()
        var cursor = 0
        groupedApps.forEach { (letter, apps) ->
            map[letter] = cursor
            cursor += 1 + apps.size
        }
        map
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ),
        exit = fadeOut() + slideOutVertically(
            targetOffsetY = { it / 2 },
            animationSpec = spring(stiffness = Spring.StiffnessMedium)
        ),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(glass.sheetFill)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                // Drag grabber pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDismiss() }
                        .padding(top = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 38.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                    )
                }

                // Header row: Large title + view mode toggle + hidden apps button + close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp, start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.drawer_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.hiddenAppInfos.isNotEmpty() || uiState.settings.hasPinLock) {
                            IconButton(
                                onClick = onOpenHiddenApps,
                                modifier = Modifier.testTag("drawer_hidden_apps_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = stringResource(R.string.drawer_hidden_apps_shortcut),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val next = if (uiState.settings.drawerViewMode == DrawerViewMode.GRID) {
                                    DrawerViewMode.LIST
                                } else {
                                    DrawerViewMode.GRID
                                }
                                onToggleViewMode(next)
                            },
                            modifier = Modifier.testTag("drawer_view_toggle")
                        ) {
                            Icon(
                                imageVector = if (uiState.settings.drawerViewMode == DrawerViewMode.GRID) {
                                    Icons.AutoMirrored.Outlined.FormatListBulleted
                                } else {
                                    Icons.Outlined.GridView
                                },
                                contentDescription = if (uiState.settings.drawerViewMode == DrawerViewMode.GRID) {
                                    stringResource(R.string.drawer_view_list)
                                } else {
                                    stringResource(R.string.drawer_view_grid)
                                },
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("drawer_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.action_done),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Frosted universal search pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .frostedGlass(
                            shape = RoundedCornerShape(18.dp),
                            fillColor = glass.searchPillFill,
                            borderColor = glass.borderHighlight.copy(alpha = 0.65f),
                            elevation = 0.dp,
                            sheenAlpha = 0.1f
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (uiState.searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.drawer_search_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = uiState.searchQuery,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (uiState.searchQuery.isNotBlank()) {
                                        onOpenWebSearch(uiState.searchQuery)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_search_input")
                        )
                    }
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.drawer_clear_search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Universal Search Results mode vs Browse mode
                if (uiState.searchQuery.isNotBlank()) {
                    UniversalSearchResults(
                        query = uiState.searchQuery,
                        apps = filteredApps,
                        contacts = uiState.contactResults,
                        settingsShortcuts = uiState.settingResults,
                        hasContactsPermission = uiState.hasContactsPermission,
                        iconPackVersion = uiState.iconPackVersion,
                        loadIcon = loadIcon,
                        onLaunchApp = { app ->
                            onLaunchApp(app)
                            onDismiss()
                        },
                        onLongPressApp = onLongPressApp,
                        onOpenContact = onOpenContact,
                        onRequestContactsPermission = onRequestContactsPermission,
                        onOpenSettingShortcut = onOpenSettingShortcut,
                        onOpenWebSearch = onOpenWebSearch,
                        modifier = Modifier.weight(1f)
                    )
                } else if (uiState.settings.drawerViewMode == DrawerViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(uiState.settings.gridColumns.coerceIn(4, 5)),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("drawer_apps_grid")
                    ) {
                        items(filteredApps, key = { it.componentKey }) { app ->
                            AppIconTile(
                                app = app,
                                iconPackVersion = uiState.iconPackVersion,
                                loadIcon = loadIcon,
                                showLabel = true,
                                iconSize = 56.dp,
                                useWallpaperLabelShadow = false,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                onClick = {
                                    onLaunchApp(app)
                                    onDismiss()
                                },
                                onLongClick = { onLongPressApp(app) }
                            )
                        }
                    }
                } else {
                    // Alphabetical List view with A-Z fast-scroll rail
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(end = 34.dp, bottom = 28.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("drawer_apps_list")
                        ) {
                            groupedApps.forEach { (letter, apps) ->
                                item(key = "header_$letter") {
                                    Text(
                                        text = letter.toString(),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(
                                            start = 6.dp,
                                            top = 14.dp,
                                            bottom = 6.dp
                                        )
                                    )
                                }
                                items(apps, key = { it.componentKey }) { app ->
                                    AppListRow(
                                        app = app,
                                        iconPackVersion = uiState.iconPackVersion,
                                        loadIcon = loadIcon,
                                        onClick = {
                                            onLaunchApp(app)
                                            onDismiss()
                                        },
                                        onLongClick = { onLongPressApp(app) }
                                    )
                                }
                            }
                        }

                        FastScrollIndex(
                            letters = indexLetters,
                            onLetterSelected = { letter ->
                                val idx = letterToListIndex[letter] ?: return@FastScrollIndex
                                scope.launch { listState.scrollToItem(idx) }
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppListRow(
    app: AppInfo,
    iconPackVersion: Int,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val bmp by produceState<Bitmap?>(null, app.componentKey, iconPackVersion) {
        value = loadIcon(app)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SquircleIconImage(bitmap = bmp, label = app.label, iconSize = 44.dp)
        Text(
            text = app.label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun UniversalSearchResults(
    query: String,
    apps: List<AppInfo>,
    contacts: List<SearchItem.ContactItem>,
    settingsShortcuts: List<SearchItem.SettingShortcut>,
    hasContactsPermission: Boolean,
    iconPackVersion: Int,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onOpenContact: (SearchItem.ContactItem) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenSettingShortcut: (SearchItem.SettingShortcut) -> Unit,
    onOpenWebSearch: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (apps.isNotEmpty()) {
            item { SearchSectionTitle(stringResource(R.string.search_section_apps)) }
            items(apps.take(8), key = { "search_app_${it.componentKey}" }) { app ->
                AppListRow(
                    app = app,
                    iconPackVersion = iconPackVersion,
                    loadIcon = loadIcon,
                    onClick = { onLaunchApp(app) },
                    onLongClick = { onLongPressApp(app) }
                )
            }
        }

        if (settingsShortcuts.isNotEmpty()) {
            item { SearchSectionTitle(stringResource(R.string.search_section_settings)) }
            items(settingsShortcuts, key = { "setting_${it.id}" }) { shortcut ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSettingShortcut(shortcut) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = shortcut.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = shortcut.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { SearchSectionTitle(stringResource(R.string.search_section_contacts)) }
        if (!hasContactsPermission) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.search_contacts_permission_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(onClick = onRequestContactsPermission) {
                            Text(stringResource(R.string.search_contacts_permission_cta))
                        }
                    }
                }
            }
        } else if (contacts.isNotEmpty()) {
            items(contacts, key = { "contact_${it.id}" }) { contact ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenContact(contact) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = contact.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            contact.phoneNumber?.let { number ->
                                Text(
                                    text = number,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenWebSearch(query) }
                    .testTag("search_web_fallback_row")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.search_web_prefix, query.trim()),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
    )
}
