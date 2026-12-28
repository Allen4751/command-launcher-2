package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass

/**
 * Minimalist pill-shaped page indicator with animated active capsule width.
 */
@Composable
fun PageIndicator(
    pageCount: Int,
    currentPage: Int,
    onPageSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (pageCount <= 1) return
    val glass = LocalAuraGlass.current

    Row(
        modifier = modifier
            .frostedGlass(
                shape = CircleShape,
                fillColor = glass.dockFill.copy(alpha = 0.55f),
                borderColor = glass.borderHighlight.copy(alpha = 0.6f),
                elevation = 2.dp,
                sheenAlpha = 0.1f
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { index ->
            val isSelected = index == currentPage
            val width by animateDpAsState(
                targetValue = if (isSelected) 18.dp else 6.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "indicator_width"
            )
            val color by animateColorAsState(
                targetValue = if (isSelected) glass.pillIndicatorActive else glass.pillIndicatorInactive,
                label = "indicator_color"
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .width(width)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(color)
                    .semantics { contentDescription = "Page ${index + 1} of $pageCount" }
                    .testTag("page_indicator_$index")
                    .clickable { onPageSelected(index) }
            )
        }
    }
}
