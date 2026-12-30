package com.example.ui.home

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.Animatable
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.runtime.key
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppInfo
import com.example.domain.LauncherNotification
import com.example.ui.components.SquircleIconImage
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass
import kotlinx.coroutines.delay

/**
 * Floating frosted-glass notification card at the top of Home. Only the newest is shown: the one
 * before it slides away as the new one drops in.
 */
@Composable
fun GlassNotificationBanners(
    notifications: List<LauncherNotification>,
    appsByPackage: Map<String, AppInfo>,
    iconPackVersion: Int,
    getCachedIcon: (AppInfo) -> Bitmap?,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onOpen: (LauncherNotification) -> Unit,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = notifications.firstOrNull(),
        // An update to the same notification changes its text in place, with no handover.
        contentKey = { it?.key },
        transitionSpec = {
            (EnterTransition.None togetherWith
                (slideOutHorizontally(tween(320)) { it } + fadeOut(tween(320))))
                .using(SizeTransform(clip = false))
        },
        contentAlignment = Alignment.TopCenter,
        label = "notification_banner",
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) { notification ->
        if (notification == null) {
            Spacer(modifier = Modifier.fillMaxWidth())
        } else {
            BannerCard(
                current = notification,
                app = appsByPackage[notification.packageName],
                iconPackVersion = iconPackVersion,
                getCachedIcon = getCachedIcon,
                loadIcon = loadIcon,
                onOpen = onOpen,
                onDismiss = { onDismiss(notification.key) }
            )
        }
    }
}

@Composable
private fun BannerCard(
    current: LauncherNotification,
    app: AppInfo?,
    iconPackVersion: Int,
    getCachedIcon: (AppInfo) -> Bitmap?,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onOpen: (LauncherNotification) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalAuraGlass.current
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var held by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    fun close() {
        shown.targetState = false
    }

    // Removed only once the closing animation has finished.
    LaunchedEffect(shown.isIdle, shown.currentState) {
        if (shown.isIdle && !shown.currentState && !shown.targetState) dismiss()
    }

    // The countdown waits while a finger is on the card, and restarts if its content changes.
    LaunchedEffect(current.timestamp, held) {
        if (!held) {
            delay(4500L)
            close()
        }
    }

    AnimatedVisibility(
        visibleState = shown,
        enter = fadeIn() + slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { -it })
    ) {
        val bmp by produceState<Bitmap?>(
            initialValue = app?.let(getCachedIcon),
            key1 = current.packageName,
            key2 = iconPackVersion
        ) {
            if (value == null && app != null) value = loadIcon(app)
        }

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = offsetX.value
                        translationY = offsetY.value
                        alpha = 1f - (abs(offsetX.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.8f)
                    }
                    // Swipe left, right or up to put the banner away.
                    .pointerInput(current.key) {
                        fun settle() {
                            held = false
                            scope.launch { offsetX.animateTo(0f) }
                            scope.launch { offsetY.animateTo(0f) }
                        }
                        detectDragGestures(
                            onDragStart = { held = true },
                            onDragCancel = { settle() },
                            onDragEnd = {
                                val x = offsetX.value
                                when {
                                    abs(x) > size.width * 0.25f -> scope.launch {
                                        offsetX.animateTo(if (x > 0) size.width * 1.3f else -size.width * 1.3f)
                                        close()
                                    }
                                    offsetY.value < -28.dp.toPx() -> close()
                                    else -> settle()
                                }
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                scope.launch {
                                    offsetX.snapTo(offsetX.value + amount.x)
                                    offsetY.snapTo((offsetY.value + amount.y).coerceAtMost(0f))
                                }
                            }
                        )
                    }
                    .frostedGlass(
                        shape = RoundedCornerShape(26.dp),
                        fillColor = glass.surfaceFill,
                        borderColor = glass.borderHighlight,
                        elevation = 16.dp,
                        sheenAlpha = 0.22f
                    )
                    .clickable { onOpen(current) }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("glass_notification_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SquircleIconImage(
                    bitmap = bmp,
                    label = current.appName,
                    iconSize = 38.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatRelativeTime(current.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    if (current.text.isNotBlank()) {
                        Text(
                            text = current.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { close() }) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss notification banner",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Full-screen iPhone-inspired translucent Control & Notification Center overlay.
 * Lets Aura's real GPU-blurred wallpaper glow directly through the glass veil behind
 * live Quick Control tiles (Wi-Fi, Data, Bluetooth, Airplane, Torch, Rotate, Sound, Volume)
 * and frosted Notification cards — zero root access required.
 */
@Composable
fun GlassNotificationCenter(
    visible: Boolean,
    hasPermission: Boolean,
    notifications: List<LauncherNotification>,
    appsByPackage: Map<String, AppInfo>,
    iconPackVersion: Int,
    getCachedIcon: (AppInfo) -> Bitmap?,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onDismiss: () -> Unit,
    onOpenNotification: (LauncherNotification) -> Unit,
    onDismissNotification: (String) -> Unit,
    onClearAll: () -> Unit,
    onOpenSystemShade: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = visible) { onDismiss() }

    val context = LocalContext.current
    val glass = LocalAuraGlass.current
    var dragUp by remember { mutableFloatStateOf(0f) }
    val panelOffset = remember { Animatable(0f) }
    val panelScope = rememberCoroutineScope()
    LaunchedEffect(visible) { if (visible) panelOffset.snapTo(0f) }
    val currentDismiss by rememberUpdatedState(onDismiss)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
            slideInVertically(
                initialOffsetY = { -it / 3 },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { -it / 3 }),
        modifier = modifier.fillMaxSize()
    ) {
        // Swiping up closes the panel: directly on fixed areas, or once the list has no further to go.
        val closeDistance = with(LocalDensity.current) { 72.dp.toPx() }
        fun drag(dy: Float) {
            panelScope.launch { panelOffset.snapTo((panelOffset.value + dy).coerceAtMost(0f)) }
        }
        // Lifting the finger either sends the panel the rest of the way or lets it spring back.
        fun release() {
            if (panelOffset.value < -closeDistance) {
                panelScope.launch { panelOffset.animateTo(-closeDistance * 6f) }
                currentDismiss()
            } else {
                panelScope.launch {
                    panelOffset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                }
            }
        }
        val closeOnOverscroll = remember(closeDistance) {
            object : NestedScrollConnection {
                // Dragging back down returns the panel before the list starts to scroll.
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput || available.y <= 0f || panelOffset.value >= 0f) {
                        return Offset.Zero
                    }
                    val used = minOf(available.y, -panelOffset.value)
                    drag(used)
                    return Offset(0f, used)
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
                    drag(available.y)
                    return Offset(0f, available.y)
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (panelOffset.value >= 0f) return Velocity.Zero
                    release()
                    return available
                }
            }
        }
        // Lightweight translucent veil so the blurred wallpaper underneath visibly shines through like iOS
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { currentDismiss() } }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { _, dy -> drag(dy) },
                        onDragEnd = { release() },
                        onDragCancel = { release() }
                    )
                }
                // Below the gesture handlers, so moving the panel does not move what they measure.
                .graphicsLayer {
                    translationY = panelOffset.value
                    alpha = 1f + (panelOffset.value / size.height.coerceAtLeast(1f)).coerceIn(-0.6f, 0f)
                }
                .background(glass.controlCenterVeil)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                // On tall screens the controls stay put and only the notifications scroll.
                val pinControls = LocalConfiguration.current.screenHeightDp >= 680
                val controls: @Composable () -> Unit = {
                        GlassControlCenterSection(
                            onOpenSystemShade = {
                                onDismiss()
                                onOpenSystemShade()
                            }
                        )
                }
                val header: @Composable () -> Unit = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, start = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.notifications_title),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = glass.iconLabelText
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (hasPermission && notifications.isNotEmpty()) {
                                    TextButton(
                                        onClick = onClearAll,
                                        modifier = Modifier.testTag("notifications_clear_all")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notifications_clear_all),
                                            color = glass.iconLabelText
                                        )
                                    }
                                }
                                IconButton(onClick = onDismiss) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.action_done),
                                        tint = glass.iconLabelText
                                    )
                                }
                            }
                        }
                }
                if (pinControls) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        controls()
                        header()
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .nestedScroll(closeOnOverscroll)
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!pinControls) {
                        item(key = "cc_panel") { controls() }
                        item(key = "notif_header") { header() }
                    }

                    if (!hasPermission) {
                        item(key = "notif_permission_card") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .frostedGlass(
                                        shape = RoundedCornerShape(26.dp),
                                        fillColor = glass.controlTileFill,
                                        borderColor = glass.borderHighlight,
                                        elevation = 6.dp,
                                        sheenAlpha = 0.20f
                                    )
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsActive,
                                    contentDescription = null,
                                    tint = glass.accentBlue,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = stringResource(R.string.notif_restricted_title),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = glass.iconLabelText
                                )
                                Text(
                                    text = stringResource(R.string.notif_restricted_steps),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.iconLabelText.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                        data = Uri.fromParts("package", context.packageName, null)
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("open_app_info_restricted_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notif_step_app_info),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("grant_notification_access_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notif_step_allow_access),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    } else if (notifications.isEmpty()) {
                        item(key = "notif_empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .frostedGlass(
                                        shape = RoundedCornerShape(24.dp),
                                        fillColor = glass.controlTileFill,
                                        borderColor = glass.borderHighlight,
                                        elevation = 4.dp,
                                        sheenAlpha = 0.16f
                                    )
                                    .padding(vertical = 24.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsNone,
                                    contentDescription = null,
                                    tint = glass.iconLabelText.copy(alpha = 0.72f),
                                    modifier = Modifier.size(30.dp)
                                )
                                Text(
                                    text = stringResource(R.string.notifications_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.iconLabelText.copy(alpha = 0.82f)
                                )
                            }
                        }
                    } else {
                        items(notifications, key = { it.key }) { item ->
                            GlassNotificationCard(
                                notification = item,
                                app = appsByPackage[item.packageName],
                                iconPackVersion = iconPackVersion,
                                getCachedIcon = getCachedIcon,
                                loadIcon = loadIcon,
                                onOpen = {
                                    onDismiss()
                                    onOpenNotification(item)
                                },
                                onDismiss = { onDismissNotification(item.key) }
                            )
                        }
                    }

                    // Honest explanation of Android's no-root boundary
                    item(key = "no_root_note") {
                        Text(
                            text = stringResource(R.string.cc_no_root_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.iconLabelText.copy(alpha = 0.68f),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }

                // Bottom drag handle to close
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { dragUp = 0f },
                                onVerticalDrag = { _, dy -> dragUp += dy },
                                onDragEnd = {
                                    if (dragUp < -48f) onDismiss()
                                    dragUp = 0f
                                }
                            )
                        }
                        .clickable { onDismiss() }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 5.dp)
                            .clip(CircleShape)
                            .background(glass.iconLabelText.copy(alpha = 0.45f))
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassNotificationCard(
    notification: LauncherNotification,
    app: AppInfo?,
    iconPackVersion: Int,
    getCachedIcon: (AppInfo) -> Bitmap?,
    loadIcon: suspend (AppInfo) -> Bitmap?,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalAuraGlass.current
    val bmp by produceState<Bitmap?>(
        initialValue = app?.let(getCachedIcon),
        key1 = notification.packageName,
        key2 = iconPackVersion
    ) {
        if (value == null && app != null) value = loadIcon(app)
    }

    val offsetX = remember(notification.key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = offsetX.value
                alpha = 1f - (abs(offsetX.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.8f)
            }
            .pointerInput(notification.key, notification.isClearable) {
                if (!notification.isClearable) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(offsetX.value) > size.width * 0.3f) {
                                offsetX.animateTo(if (offsetX.value > 0) size.width * 1.2f else -size.width * 1.2f)
                                dismiss()
                            } else {
                                offsetX.animateTo(0f)
                            }
                        }
                    },
                    onDragCancel = { scope.launch { offsetX.animateTo(0f) } },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        scope.launch { offsetX.snapTo(offsetX.value + dx) }
                    }
                )
            }
            .frostedGlass(
                shape = RoundedCornerShape(24.dp),
                fillColor = glass.controlTileFill,
                borderColor = glass.borderHighlight,
                elevation = 4.dp,
                sheenAlpha = 0.18f
            )
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SquircleIconImage(
            bitmap = bmp,
            label = notification.appName,
            iconSize = 40.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = notification.appName.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.iconLabelText.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatRelativeTime(notification.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.iconLabelText.copy(alpha = 0.72f)
                )
            }
            Text(
                text = notification.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = glass.iconLabelText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (notification.text.isNotBlank()) {
                Text(
                    text = notification.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.iconLabelText.copy(alpha = 0.80f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (notification.isClearable) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss notification",
                    tint = glass.iconLabelText.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private fun formatRelativeTime(timestampMillis: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMillis) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "now"
        diffSec < 3600 -> "${diffSec / 60}m"
        diffSec < 86_400 -> "${diffSec / 3600}h"
        else -> "${diffSec / 86_400}d"
    }
}
