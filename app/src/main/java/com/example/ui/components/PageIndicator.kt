package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAuraGlass
import com.example.ui.theme.frostedGlass

/**
 * Sleek iOS-inspired frosted pill page indicator with compact animated dots.
 * Keeps visual pill height razor-slim (~24dp) while reserving comfortable tap targets
 * on the outer hit container without inflating the pill itself.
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
                fillColor = glass.dockFill.copy(alpha = 0.72f),
                borderColor = glass.borderHighlight.copy(alpha = 0.75f),
                elevation = 2.dp,
                sheenAlpha = 0.14f
            )
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { index ->
            val isSelected = index == currentPage
            val dotWidth by animateDpAsState(
                targetValue = if (isSelected) 16.dp else 6.dp,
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
                    .height(22.dp)
                    .width(dotWidth + 10.dp)
                    .semantics { contentDescription = "Page ${index + 1} of $pageCount" }
                    .testTag("page_indicator_$index")
                    .clickable(
                        role = Role.Tab,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onPageSelected(index) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(dotWidth)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
        }
    }
}
