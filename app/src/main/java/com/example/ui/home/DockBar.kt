package com.example.ui.home

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalConfiguration
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.AppInfo
import com.example.ui.components.AppIconTile
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass

/**
 * Floating frosted-glass bottom dock housing 4–5 pinned squircle apps.
 * Explicitly respects navigation bar insets for edge-to-edge gesture/button nav.
 */
@Composable
fun DockBar(
    dockApps: List<AppInfo>,
    badgeCounts: Map<String, Int>,
    showBadges: Boolean,
    iconPackVersion: Int,
    getCachedIcon: (AppInfo) -> Bitmap?,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onLaunchApp: (AppInfo, View?) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    itemModifier: (AppInfo) -> Modifier = { Modifier }
) {
    val glass = LocalAuraGlass.current
    val dockShape = RoundedCornerShape(32.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = if (compact) 2.dp else 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .frostedGlass(
                    shape = dockShape,
                    fillColor = glass.dockFill,
                    borderColor = glass.borderHighlight,
                    elevation = 12.dp,
                    borderWidth = 0.85.dp,
                    sheenAlpha = 0.18f
                )
                .padding(horizontal = 14.dp, vertical = if (compact) 2.dp else 12.dp)
                .heightIn(min = if (compact) 44.dp else 80.dp)
                .testTag("home_dock_bar"),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockApps.forEach { app ->
                key(app.componentKey) {
                AppIconTile(
                    app = app,
                    iconPackVersion = iconPackVersion,
                    cachedBitmap = getCachedIcon(app),
                    loadIcon = loadIcon,
                    badgeCount = if (showBadges) badgeCounts[app.packageName] ?: 0 else 0,
                    showLabel = false,
                    // Five icons on a narrow phone need to shrink to avoid overlapping.
                    iconSize = if (compact) 40.dp else minOf(
                        56.dp,
                        ((LocalConfiguration.current.screenWidthDp - 60) / dockApps.size - 10).dp
                    ),
                    onClick = { onLaunchApp(app, null) },
                    onLaunchWithView = { view -> onLaunchApp(app, view) },
                    onLongClick = { onLongPressApp(app) },
                    modifier = Modifier
                        .weight(1f)
                        .then(itemModifier(app))
                        .testTag("dock_app_${app.packageName}")
                )
                }
            }
        }
    }
}
