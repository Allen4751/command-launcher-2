package com.example.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.LauncherSettings
import com.example.domain.WallpaperRotationInterval
import com.example.domain.WallpaperSource

/**
 * Clean opaque wallpaper selector sheet (prevents Settings text ghosting through):
 * - Bundled Aurora / Dusk / Mist art
 * - Single custom photo via zero-permission Android Photo Picker
 * - **Auto-Rotate Gallery Slideshow** (up to 20 images, tap to preview, all 5 intervals visible via FlowRow)
 * - System / Live wallpaper picker
 * - Sleek iOS-style circular-thumb Blur & Dim sliders (live preview, single DataStore write on release)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WallpaperPickerSheet(
    settings: LauncherSettings,
    onDismiss: () -> Unit,
    onSelectWallpaper: (WallpaperSource, String?) -> Unit,
    onAddRotationUris: (List<String>) -> Unit,
    onRemoveRotationUri: (String) -> Unit,
    onSelectRotationIndex: (Int) -> Unit,
    onClearRotationUris: () -> Unit,
    onSetRotationInterval: (WallpaperRotationInterval) -> Unit,
    onRotateNow: () -> Unit,
    onBlurPreview: (Float?) -> Unit,
    onDimPreview: (Float?) -> Unit,
    onBlurChanged: (Float) -> Unit,
    onDimChanged: (Float) -> Unit,
    onBreathingParallaxChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var draftBlur by remember(settings.wallpaperBlurDp) { mutableFloatStateOf(settings.wallpaperBlurDp) }
    var draftDim by remember(settings.wallpaperDimAlpha) { mutableFloatStateOf(settings.wallpaperDimAlpha) }

    LaunchedEffect(Unit) {
        onBlurPreview(null)
        onDimPreview(null)
    }

    val dismissSafely = {
        onBlurPreview(null)
        onDimPreview(null)
        onDismiss()
    }

    val singlePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onSelectWallpaper(WallpaperSource.CUSTOM_PHOTO, uri.toString())
        }
    }

    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val saved = uris.map { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                uri.toString()
            }
            onAddRotationUris(saved)
        }
    }

    ModalBottomSheet(
        onDismissRequest = dismissSafely,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.wallpaper_picker_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Bundled art thumbnails
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BundledWallpaperCard(
                    resId = R.drawable.img_wallpaper_aurora,
                    label = "Aurora",
                    selected = settings.wallpaperSource == WallpaperSource.BUNDLED_AURORA,
                    onClick = { onSelectWallpaper(WallpaperSource.BUNDLED_AURORA, null) },
                    modifier = Modifier.weight(1f)
                )
                BundledWallpaperCard(
                    resId = R.drawable.img_wallpaper_dusk,
                    label = "Dusk",
                    selected = settings.wallpaperSource == WallpaperSource.BUNDLED_DUSK,
                    onClick = { onSelectWallpaper(WallpaperSource.BUNDLED_DUSK, null) },
                    modifier = Modifier.weight(1f)
                )
                BundledWallpaperCard(
                    resId = R.drawable.img_wallpaper_mist,
                    label = "Mist",
                    selected = settings.wallpaperSource == WallpaperSource.BUNDLED_MIST,
                    onClick = { onSelectWallpaper(WallpaperSource.BUNDLED_MIST, null) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Single Photo & System Live buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        singlePhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallpaper_choose_photo_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.wallpaper_choose_photo), maxLines = 1)
                }

                FilledTonalButton(
                    onClick = {
                        onSelectWallpaper(WallpaperSource.SYSTEM_LIVE, null)
                        val intent = Intent(Intent.ACTION_SET_WALLPAPER).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallpaper_live_picker_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.wallpaper_system_picker), maxLines = 1)
                }
            }

            // Auto-Rotate Gallery Slideshow section (opaque card)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.wallpaper_rotation_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (settings.wallpaperRotationUris.size >= 2) {
                                TextButton(
                                    onClick = onRotateNow,
                                    modifier = Modifier.testTag("wallpaper_swap_now_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Shuffle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.wallpaper_rotation_next_now))
                                }
                            }
                            if (settings.wallpaperRotationUris.isNotEmpty()) {
                                TextButton(
                                    onClick = onClearRotationUris,
                                    modifier = Modifier.testTag("wallpaper_clear_rotation_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.wallpaper_rotation_clear),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    if (settings.wallpaperRotationUris.isEmpty()) {
                        Text(
                            text = stringResource(R.string.wallpaper_rotation_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.wallpaper_rotation_tap_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            settings.wallpaperRotationUris.forEachIndexed { idx, uriStr ->
                                val isCurrent = settings.wallpaperSource == WallpaperSource.ROTATION &&
                                    settings.wallpaperRotationIndex.mod(settings.wallpaperRotationUris.size) == idx
                                Box(
                                    modifier = Modifier
                                        .size(width = 68.dp, height = 98.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (isCurrent) 2.5.dp else 0.75.dp,
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable(role = Role.Button) { onSelectRotationIndex(idx) }
                                ) {
                                    AsyncImage(
                                        model = Uri.parse(uriStr),
                                        contentDescription = "Rotation wallpaper ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .minimumInteractiveComponentSize()
                                            .clickable(
                                                role = Role.Button,
                                                onClickLabel = "Remove wallpaper ${idx + 1}",
                                                onClick = { onRemoveRotationUri(uriStr) }
                                            ),
                                        contentAlignment = Alignment.TopEnd
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(4.dp)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.65f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Remove wallpaper",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            multiPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallpaper_add_rotation_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${stringResource(R.string.wallpaper_rotation_add_photos)} (${settings.wallpaperRotationUris.size}/20)"
                        )
                    }

                    // FlowRow ensures all 5 intervals (Off, 10m, 30m, 60m, 3 days) are visible at once
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WallpaperRotationInterval.entries.forEach { interval ->
                            val label = when (interval) {
                                WallpaperRotationInterval.OFF -> stringResource(R.string.wallpaper_rotation_off)
                                WallpaperRotationInterval.MINUTES_10 -> stringResource(R.string.wallpaper_rotation_10m)
                                WallpaperRotationInterval.MINUTES_30 -> stringResource(R.string.wallpaper_rotation_30m)
                                WallpaperRotationInterval.MINUTES_60 -> stringResource(R.string.wallpaper_rotation_60m)
                                WallpaperRotationInterval.DAYS_3 -> stringResource(R.string.wallpaper_rotation_3d)
                            }
                            FilterChip(
                                selected = settings.wallpaperRotationInterval == interval,
                                onClick = { onSetRotationInterval(interval) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("rotation_interval_${interval.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Blur & Dim & Breathing Parallax controls (opaque card + crisp iOS circular sliders)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.wallpaper_blur_label),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = "${draftBlur.toInt()} dp",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    AuraSlider(
                        value = draftBlur,
                        valueRange = 0f..28f,
                        onValueChange = {
                            draftBlur = it
                            onBlurPreview(it)
                        },
                        onValueChangeFinished = {
                            onBlurChanged(draftBlur)
                            onBlurPreview(null)
                        },
                        modifier = Modifier.testTag("wallpaper_blur_slider")
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.wallpaper_dim_label),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = "${(draftDim * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    AuraSlider(
                        value = draftDim,
                        valueRange = 0f..0.65f,
                        onValueChange = {
                            draftDim = it
                            onDimPreview(it)
                        },
                        onValueChangeFinished = {
                            onDimChanged(draftDim)
                            onDimPreview(null)
                        },
                        modifier = Modifier.testTag("wallpaper_dim_slider")
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.wallpaper_parallax_label),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Switch(
                            checked = settings.breathingParallax,
                            onCheckedChange = onBreathingParallaxChanged
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean iOS-style slider with a slim capsule track and crisp circular thumb
 * (replaces the tall vertical Expressive M3 handle).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuraSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceVariant
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        modifier = modifier.fillMaxWidth(),
        thumb = {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .shadow(elevation = 3.dp, shape = CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(0.75.dp, Color.Black.copy(alpha = 0.08f), CircleShape)
            )
        },
        track = { sliderState ->
            val fraction = ((sliderState.value - sliderState.valueRange.start) /
                (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                    .coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(inactiveColor),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(activeColor)
                )
            }
        }
    )
}

@Composable
private fun BundledWallpaperCard(
    resId: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(resId) else null
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("wallpaper_preset_${label.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 14f)
                .clip(RoundedCornerShape(18.dp))
                .border(
                    width = if (selected) 2.5.dp else 0.75.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            AsyncImage(
                model = resId,
                contentDescription = label,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}
