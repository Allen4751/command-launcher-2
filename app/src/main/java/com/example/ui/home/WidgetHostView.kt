package com.example.ui.home

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.background
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.domain.WidgetData
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass

/**
 * Hosts a real Android [android.appwidget.AppWidgetHostView] inside a frosted glass container,
 * with inline resize controls when the user is in edit mode.
 */
@Composable
fun HostedWidgetCard(
    widget: WidgetData,
    appWidgetHost: AppWidgetHost?,
    isEditing: Boolean,
    maxCols: Int,
    maxRows: Int,
    onResize: (colSpan: Int, rowSpan: Int) -> Unit,
    onRemove: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    onViewReady: (View) -> Unit = {}
) {
    val context = LocalContext.current
    val glass = LocalAuraGlass.current
    val appWidgetManager = remember(context) { AppWidgetManager.getInstance(context) }
    val providerInfo = remember(widget.appWidgetId) {
        if (widget.appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            runCatching { appWidgetManager.getAppWidgetInfo(widget.appWidgetId) }.getOrNull()
        } else {
            null
        }
    }

    val latestLongPress by rememberUpdatedState(onLongPress)
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .frostedGlass(
                shape = RoundedCornerShape(24.dp),
                fillColor = glass.surfaceFill.copy(alpha = 0.72f),
                borderColor = glass.borderHighlight,
                elevation = 2.dp
            )
            // Watch for a long press before the widget's own views take the touch.
            .pointerInput(isEditing) {
                if (isEditing) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val movedOrLifted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                .firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed || change.isConsumed ||
                                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                            ) break
                        }
                        true
                    }
                    if (movedOrLifted == null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestLongPress()
                        // Swallow the rest so the widget doesn't also register a tap.
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                }
            }
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (appWidgetHost != null && providerInfo != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
            ) {
                val widthDp = maxWidth.value.toInt()
                val heightDp = maxHeight.value.toInt()
                AndroidView(
                    factory = { ctx: Context ->
                        appWidgetHost.createView(ctx, widget.appWidgetId, providerInfo).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }.also(onViewReady)
                    },
                    // Tell the provider how much room it has so it can draw its real content.
                    update = { view ->
                        runCatching {
                            @Suppress("DEPRECATION")
                            view.updateAppWidgetSize(Bundle(), widthDp, heightDp, widthDp, heightDp)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Text(
                text = widget.label.ifBlank { stringResource(R.string.widget_unavailable) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isEditing) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                    .pointerInput(Unit) { detectTapGestures {} },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                TextButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_remove_widget),
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onResize((widget.colSpan - 1).coerceAtLeast(1), widget.rowSpan) }) {
                        Text("W−")
                    }
                    TextButton(onClick = { onResize((widget.colSpan + 1).coerceAtMost(maxCols), widget.rowSpan) }) {
                        Text("W+")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        onResize(widget.colSpan, (minOf(widget.rowSpan, maxRows) - 1).coerceAtLeast(1))
                    }) { Text("H−") }
                    TextButton(onClick = { onResize(widget.colSpan, (widget.rowSpan + 1).coerceAtMost(maxRows)) }) {
                        Text("H+")
                    }
                }
            }
        }
    }
}
