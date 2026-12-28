package com.example.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalAuraGlass

/**
 * Long-press empty home space quick menu:
 * Widgets, Theme, Launcher Settings, Wallpaper, Notifications, and Edit Layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmptySpaceActionsSheet(
    onDismiss: () -> Unit,
    onOpenWidgets: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenNotifications: () -> Unit,
    onToggleEditLayout: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val glass = LocalAuraGlass.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.customize_home_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionTile(
                    icon = Icons.Outlined.Widgets,
                    label = stringResource(R.string.action_widgets),
                    onClick = { onDismiss(); onOpenWidgets() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("empty_action_widgets")
                )
                QuickActionTile(
                    icon = Icons.Outlined.Palette,
                    label = stringResource(R.string.action_theme),
                    onClick = { onDismiss(); onOpenTheme() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("empty_action_theme")
                )
                QuickActionTile(
                    icon = Icons.Outlined.Settings,
                    label = stringResource(R.string.action_launcher_settings),
                    onClick = { onDismiss(); onOpenSettings() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("empty_action_settings")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionTile(
                    icon = Icons.Outlined.Wallpaper,
                    label = stringResource(R.string.action_wallpaper),
                    onClick = { onDismiss(); onOpenWallpaper() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("empty_action_wallpaper")
                )
                QuickActionTile(
                    icon = Icons.Outlined.Notifications,
                    label = stringResource(R.string.action_notifications),
                    onClick = { onDismiss(); onOpenNotifications() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("empty_action_notifications")
                )
                QuickActionTile(
                    icon = Icons.Outlined.DashboardCustomize,
                    label = stringResource(R.string.action_edit_layout),
                    onClick = { onDismiss(); onToggleEditLayout() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("empty_action_edit")
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(94.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}
