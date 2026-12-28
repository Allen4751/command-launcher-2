package com.example.ui.home

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.view.ViewGroup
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
    modifier: Modifier = Modifier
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

    val targetHeight = (widget.rowSpan * 92).dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .frostedGlass(
                shape = RoundedCornerShape(24.dp),
                fillColor = glass.surfaceFill.copy(alpha = 0.72f),
                borderColor = glass.borderHighlight,
                elevation = 6.dp
            )
            .padding(if (isEditing) 8.dp else 4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(targetHeight)
                .clip(RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (appWidgetHost != null && providerInfo != null) {
                AndroidView(
                    factory = { ctx: Context ->
                        appWidgetHost.createView(ctx, widget.appWidgetId, providerInfo).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setAppWidget(widget.appWidgetId, providerInfo)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Widgets,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = widget.label.ifBlank { stringResource(R.string.widget_unavailable) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (isEditing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${widget.colSpan}×${widget.rowSpan}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onResize((widget.colSpan - 1).coerceAtLeast(1), widget.rowSpan) }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "Narrow widget",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onResize((widget.colSpan + 1).coerceAtMost(maxCols), widget.rowSpan) }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Widen widget",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onResize(widget.colSpan, (widget.rowSpan + 1).coerceAtMost(maxRows)) }
                    ) {
                        Text(
                            text = "H+",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { onResize(widget.colSpan, (widget.rowSpan - 1).coerceAtLeast(1)) }
                    ) {
                        Text(
                            text = "H-",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRemove) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.action_remove_widget),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
