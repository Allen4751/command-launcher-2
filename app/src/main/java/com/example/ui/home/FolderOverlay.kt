package com.example.ui.home

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.heightIn
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppInfo
import com.example.domain.FolderData
import com.example.ui.components.AppIconTile
import com.example.ui.theme.AppIconSquircleShape
import com.example.ui.theme.FolderSquircleShape
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass

/**
 * Compact 2x2 frosted squircle preview tile for a folder sitting on the home screen grid.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderTile(
    folder: FolderData,
    appsByKey: Map<String, AppInfo>,
    iconPackVersion: Int,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    showLabel: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    getCachedIcon: (AppInfo) -> Bitmap? = { null },
    iconSize: Dp = 58.dp
) {
    val glass = LocalAuraGlass.current
    val haptic = LocalHapticFeedback.current
    val previewApps = remember(folder.appKeys, appsByKey) {
        folder.appKeys.mapNotNull { appsByKey[it] }.take(4)
    }

    Column(
        modifier = modifier
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .shadow(elevation = 4.dp, shape = FolderSquircleShape, ambientColor = glass.iconShadowTint)
                .clip(FolderSquircleShape)
                .background(glass.dockFill)
                .border(0.75.dp, glass.borderHighlight, FolderSquircleShape)
                .padding(iconSize * 0.1f),
            contentAlignment = Alignment.Center
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (row in 0..1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (col in 0..1) {
                            val idx = row * 2 + col
                            val app = previewApps.getOrNull(idx)
                            if (app != null) {
                                MiniFolderIcon(
                                    app = app,
                                    iconPackVersion = iconPackVersion,
                                    cachedBitmap = getCachedIcon(app),
                                    loadIcon = loadIcon,
                                    size = iconSize * 0.31f
                                )
                            } else {
                                Box(modifier = Modifier.size(iconSize * 0.31f))
                            }
                        }
                    }
                }
            }
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = folder.name,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium,
                    shadow = Shadow(
                        color = glass.iconLabelShadow,
                        offset = Offset(0f, 1f),
                        blurRadius = 6f
                    )
                ),
                color = glass.iconLabelText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MiniFolderIcon(
    app: AppInfo,
    iconPackVersion: Int,
    cachedBitmap: Bitmap? = null,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    size: Dp = 18.dp
) {
    val bmp by produceState<Bitmap?>(cachedBitmap, app.componentKey, iconPackVersion) {
        value = loadIcon(app) ?: value
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(AppIconSquircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Spring-animated zoom-in modal showing the contents of an opened folder with inline renaming.
 */
@Composable
fun FolderOverlay(
    folder: FolderData?,
    appsByKey: Map<String, AppInfo>,
    iconPackVersion: Int,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onRemoveAppFromFolder: (String, String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onUngroupFolder: (String) -> Unit,
    getCachedIcon: (AppInfo) -> Bitmap? = { null }
) {
    BackHandler(enabled = folder != null) { onDismiss() }

    val glass = LocalAuraGlass.current
    var editableName by remember(folder?.id) { mutableStateOf(folder?.name.orEmpty()) }
    LaunchedEffect(folder?.name) {
        if (folder != null) editableName = folder.name
    }

    // Keeps the content on screen while it animates closed.
    val lastShown = remember { arrayOfNulls<FolderData>(1) }
    if (folder != null) lastShown[0] = folder

    AnimatedVisibility(
        visible = folder != null,
        enter = fadeIn() + scaleIn(
            initialScale = 0.72f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ),
        exit = fadeOut() + scaleOut(targetScale = 0.80f)
    ) {
        val currentFolder = lastShown[0] ?: return@AnimatedVisibility
        val folderApps = remember(currentFolder.appKeys, appsByKey) {
            currentFolder.appKeys.mapNotNull { appsByKey[it] }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(glass.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (editableName.isNotBlank() && editableName != currentFolder.name) {
                            onRenameFolder(currentFolder.id, editableName)
                        }
                        onDismiss()
                    }
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .frostedGlass(
                        shape = RoundedCornerShape(34.dp),
                        fillColor = glass.sheetFill,
                        borderColor = glass.borderHighlight,
                        elevation = 22.dp,
                        sheenAlpha = 0.2f
                    )
                    .padding(horizontal = 20.dp, vertical = 22.dp)
                    .testTag("folder_overlay_card"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BasicTextField(
                        value = editableName,
                        onValueChange = {
                            editableName = it.take(24)
                            onRenameFolder(currentFolder.id, editableName)
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.headlineMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Start
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                            .testTag("folder_name_input")
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_done),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = minOf(260, LocalConfiguration.current.screenHeightDp * 2 / 5).dp)
                ) {
                    items(folderApps, key = { it.componentKey }) { app ->
                        Box(contentAlignment = Alignment.TopEnd) {
                            AppIconTile(
                                app = app,
                                iconPackVersion = iconPackVersion,
                                cachedBitmap = getCachedIcon(app),
                                loadIcon = loadIcon,
                                showLabel = true,
                                iconSize = 56.dp,
                                useWallpaperLabelShadow = false,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                onClick = {
                                    onDismiss()
                                    onLaunchApp(app)
                                },
                                onLongClick = {
                                    onRemoveAppFromFolder(currentFolder.id, app.componentKey)
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            onUngroupFolder(currentFolder.id)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("ungroup_folder_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.action_delete_folder))
                    }
                }
            }
        }
    }
}
