package com.example.ui.home

import android.media.AudioManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeMute
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AirplanemodeActive
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ControlCenterHelper
import com.example.data.ControlCenterState
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * iPhone-inspired frosted-glass Control Center panel embedded inside Aura's pull-down overlay.
 * Displays live connectivity, flashlight, rotation, sound, and media volume controls floating
 * directly over the visibly blurred wallpaper (zero root required).
 */
@Composable
fun GlassControlCenterSection(
    onOpenSystemShade: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val glass = LocalAuraGlass.current
    var torchOn by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf(ControlCenterHelper.readState(context, torchOn)) }
    var draftVolume by remember(state.mediaVolume) { mutableFloatStateOf(state.mediaVolume.toFloat()) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            state = ControlCenterHelper.readState(context, torchOn)
            now = LocalDateTime.now()
            delay(2500L)
        }
    }

    val timeLabel = remember(now.minute, now.hour) {
        now.format(DateTimeFormatter.ofPattern("H:mm", Locale.getDefault()))
    }
    val dateLabel = remember(now.dayOfYear) {
        now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()))
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Minimal iOS-style frosted clock & date header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 44.sp,
                    lineHeight = 46.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-1.4).sp
                ),
                color = glass.iconLabelText
            )
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = glass.iconLabelText.copy(alpha = 0.78f)
            )
        }

        // Top Control Row: Connectivity 2x2 glass card + Quick Hardware 2x2 tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left: Connectivity 2x2 frosted tile (Wi-Fi, Data, Bluetooth, Airplane)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .frostedGlass(
                        shape = RoundedCornerShape(26.dp),
                        fillColor = glass.controlTileFill,
                        borderColor = glass.borderHighlight,
                        elevation = 6.dp,
                        sheenAlpha = 0.20f
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ConnectivityCircleButton(
                        icon = Icons.Outlined.Wifi,
                        label = stringResource(R.string.cc_wifi),
                        active = state.wifiEnabled || state.wifiConnected,
                        activeColor = glass.accentBlue,
                        onClick = { ControlCenterHelper.openInternetPanel(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_tile_wifi")
                    )
                    ConnectivityCircleButton(
                        icon = Icons.Outlined.CellTower,
                        label = stringResource(R.string.cc_mobile_data),
                        active = state.mobileDataConnected,
                        activeColor = Color(0xFF34C759),
                        onClick = { ControlCenterHelper.openInternetPanel(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_tile_data")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ConnectivityCircleButton(
                        icon = Icons.Outlined.Bluetooth,
                        label = stringResource(R.string.cc_bluetooth),
                        active = state.bluetoothEnabled,
                        activeColor = glass.accentBlue,
                        onClick = { ControlCenterHelper.openBluetoothSettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_tile_bluetooth")
                    )
                    ConnectivityCircleButton(
                        icon = Icons.Outlined.AirplanemodeActive,
                        label = stringResource(R.string.cc_airplane),
                        active = state.airplaneModeOn,
                        activeColor = Color(0xFFFF9500),
                        onClick = { ControlCenterHelper.openAirplaneSettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_tile_airplane")
                    )
                }
            }

            // Right: Quick actions 2x2 (Torch, Auto-Rotate, Sound, System Shade)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickControlSquare(
                        icon = if (state.torchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                        label = stringResource(R.string.cc_flashlight),
                        active = state.torchOn,
                        activeColor = Color(0xFFFF9F0A),
                        onClick = {
                            if (state.hasTorch) {
                                val target = !torchOn
                                if (ControlCenterHelper.toggleTorch(context, target)) {
                                    torchOn = target
                                    state = state.copy(torchOn = target)
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_tile_torch")
                    )
                    QuickControlSquare(
                        icon = Icons.Outlined.ScreenRotation,
                        label = stringResource(R.string.cc_rotate),
                        active = state.autoRotateOn,
                        activeColor = glass.accentBlue,
                        onClick = { ControlCenterHelper.openDisplaySettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_tile_rotate")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val soundIcon = when (state.ringerMode) {
                        AudioManager.RINGER_MODE_SILENT -> Icons.AutoMirrored.Outlined.VolumeMute
                        AudioManager.RINGER_MODE_VIBRATE -> Icons.Outlined.Vibration
                        else -> Icons.AutoMirrored.Outlined.VolumeUp
                    }
                    QuickControlSquare(
                        icon = soundIcon,
                        label = state.soundLabel,
                        active = state.isSoundMuted,
                        activeColor = Color(0xFFFF453A),
                        onClick = {
                            val newMode = ControlCenterHelper.cycleRingerMode(context)
                            state = state.copy(ringerMode = newMode)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_tile_sound")
                    )
                    QuickControlSquare(
                        icon = Icons.Outlined.Tune,
                        label = stringResource(R.string.cc_system_tiles),
                        active = false,
                        activeColor = glass.accentBlue,
                        onClick = onOpenSystemShade,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_tile_system_shade")
                    )
                }
            }
        }

        // Frosted Volume slider capsule (live STREAM_MUSIC control)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .frostedGlass(
                    shape = RoundedCornerShape(22.dp),
                    fillColor = glass.controlTileFill,
                    borderColor = glass.borderHighlight,
                    elevation = 4.dp,
                    sheenAlpha = 0.18f
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (draftVolume <= 0.1f) {
                    Icons.AutoMirrored.Outlined.VolumeMute
                } else {
                    Icons.AutoMirrored.Outlined.VolumeUp
                },
                contentDescription = stringResource(R.string.cc_volume),
                tint = glass.iconLabelText,
                modifier = Modifier.size(20.dp)
            )
            Slider(
                value = draftVolume,
                onValueChange = { value ->
                    draftVolume = value
                    ControlCenterHelper.setMediaVolume(context, value.toInt())
                },
                onValueChangeFinished = {
                    state = state.copy(mediaVolume = draftVolume.toInt())
                },
                valueRange = 0f..state.maxMediaVolume.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = glass.accentBlue,
                    inactiveTrackColor = glass.iconLabelText.copy(alpha = 0.18f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .testTag("cc_volume_slider")
            )
            Text(
                text = "${((draftVolume / state.maxMediaVolume.toFloat()) * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = glass.iconLabelText.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun ConnectivityCircleButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalAuraGlass.current
    val circleColor by animateColorAsState(
        targetValue = if (active) activeColor else glass.iconLabelText.copy(alpha = 0.14f),
        label = "cc_conn_bg"
    )
    val iconTint = if (active) Color.White else glass.iconLabelText

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(circleColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = glass.iconLabelText.copy(alpha = 0.90f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickControlSquare(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalAuraGlass.current
    val bgColor by animateColorAsState(
        targetValue = if (active) activeColor else glass.controlTileFill,
        label = "cc_quick_bg"
    )
    val contentTint = if (active) Color.White else glass.iconLabelText

    Column(
        modifier = modifier
            .height(68.dp)
            .frostedGlass(
                shape = RoundedCornerShape(22.dp),
                fillColor = bgColor,
                borderColor = if (active) Color.White.copy(alpha = 0.5f) else glass.borderHighlight,
                elevation = 4.dp,
                sheenAlpha = 0.18f
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            ),
            color = contentTint.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
