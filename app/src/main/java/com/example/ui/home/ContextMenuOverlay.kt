package com.example.ui.home

import androidx.compose.material.icons.outlined.SwipeUp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppInfo
import com.example.domain.FolderData
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass

/**
 * Sleek iOS-inspired frosted context menu presented when long-pressing an app icon.
 */
@Composable
fun AppContextMenuOverlay(
    app: AppInfo?,
    folders: List<FolderData>,
    isOnHome: Boolean,
    isOnHomeGrid: Boolean,
    onAddToHome: (AppInfo) -> Unit,
    isInDock: Boolean,
    onRemoveFromDock: (AppInfo) -> Unit,
    onChooseSwipeApp: (AppInfo) -> Unit,
    onMove: () -> Unit,
    onDismiss: () -> Unit,
    onLaunch: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    onUninstall: (AppInfo) -> Unit,
    onPinToDock: (AppInfo) -> Unit,
    onCreateFolder: (AppInfo) -> Unit,
    onAddToFolder: (FolderData, AppInfo) -> Unit,
    onRemoveFromHome: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit
) {
    BackHandler(enabled = app != null) { onDismiss() }
    val glass = LocalAuraGlass.current

    // Keeps the content on screen while it animates closed.
    val lastShown = remember { arrayOfNulls<AppInfo>(1) }
    if (app != null) lastShown[0] = app

    AnimatedVisibility(
        visible = app != null,
        enter = fadeIn() + scaleIn(
            initialScale = 0.88f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ),
        exit = fadeOut() + scaleOut(targetScale = 0.90f)
    ) {
        val target = lastShown[0] ?: return@AnimatedVisibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(glass.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .frostedGlass(
                        shape = RoundedCornerShape(26.dp),
                        fillColor = glass.sheetFill,
                        borderColor = glass.borderHighlight,
                        elevation = 20.dp
                    )
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp - 48).dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp)
                    .testTag("app_context_menu")
            ) {
                Text(
                    text = target.label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
                HorizontalDivider(color = glass.borderSubtle, thickness = 0.5.dp)

                ContextMenuRow(
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    label = stringResource(R.string.action_launch),
                    onClick = { onDismiss(); onLaunch(target) }
                )
                ContextMenuRow(
                    icon = Icons.Outlined.Info,
                    label = stringResource(R.string.action_app_info),
                    onClick = { onDismiss(); onAppInfo(target) }
                )
                if (isOnHomeGrid) {
                    ContextMenuRow(
                        icon = Icons.Outlined.OpenWith,
                        label = stringResource(R.string.action_move),
                        onClick = { onDismiss(); onMove() }
                    )
                }
                if (!isOnHomeGrid) {
                    ContextMenuRow(
                        icon = Icons.Outlined.AddToHomeScreen,
                        label = stringResource(R.string.action_add_to_home),
                        onClick = { onDismiss(); onAddToHome(target) }
                    )
                }
                ContextMenuRow(
                    icon = Icons.Outlined.PushPin,
                    label = stringResource(
                        if (isInDock) R.string.action_remove_from_dock else R.string.action_add_to_dock
                    ),
                    onClick = { onDismiss(); if (isInDock) onRemoveFromDock(target) else onPinToDock(target) }
                )
                if (isInDock) {
                    ContextMenuRow(
                        icon = Icons.Outlined.SwipeUp,
                        label = stringResource(R.string.action_swipe_up_app),
                        onClick = { onDismiss(); onChooseSwipeApp(target) }
                    )
                }
                ContextMenuRow(
                    icon = Icons.Outlined.CreateNewFolder,
                    label = stringResource(R.string.action_new_folder),
                    onClick = { onDismiss(); onCreateFolder(target) }
                )
                folders.forEach { folder ->
                    ContextMenuRow(
                        icon = Icons.Outlined.FolderOpen,
                        label = "${stringResource(R.string.action_add_to_folder)}: ${folder.name}",
                        onClick = { onDismiss(); onAddToFolder(folder, target) }
                    )
                }
                if (isOnHome) {
                    ContextMenuRow(
                        icon = Icons.Outlined.RemoveCircleOutline,
                        label = stringResource(R.string.action_remove_from_home),
                        onClick = { onDismiss(); onRemoveFromHome(target) }
                    )
                }
                ContextMenuRow(
                    icon = Icons.Outlined.VisibilityOff,
                    label = stringResource(R.string.action_hide_app),
                    onClick = { onDismiss(); onHideApp(target) }
                )
                if (!target.isSystemApp) {
                    HorizontalDivider(color = glass.borderSubtle, thickness = 0.5.dp)
                    ContextMenuRow(
                        icon = Icons.Outlined.DeleteOutline,
                        label = stringResource(R.string.action_uninstall),
                        tint = glass.destructive,
                        onClick = { onDismiss(); onUninstall(target) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
