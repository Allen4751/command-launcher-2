package com.example.ui.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Parametric continuous-corner squircle (superellipse) shape inspired by iOS app icons.
 *
 * Uses `|x|^n + |y|^n = 1` with default `curvature = 4.2f` for smooth, organic curvature
 * continuity instead of abrupt circular arcs.
 */
class SquircleShape(
    private val curvature: Float = 4.2f,
    private val samplesPerQuadrant: Int = 18
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        val n = curvature.coerceAtLeast(2.0f)
        val exp = 2.0 / n
        val totalSamples = samplesPerQuadrant * 4

        for (i in 0 until totalSamples) {
            val theta = (2.0 * Math.PI * i) / totalSamples
            val cosT = cos(theta)
            val sinT = sin(theta)
            val x = halfW + halfW * sign(cosT).toFloat() * abs(cosT).pow(exp).toFloat()
            val y = halfH + halfH * sign(sinT).toFloat() * abs(sinT).pow(exp).toFloat()
            if (i == 0) {
                path.moveTo(x, y)
            } else {
                path.lineTo(x, y)
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}

val AppIconSquircleShape: Shape = SquircleShape(curvature = 4.1f)
val FolderSquircleShape: Shape = SquircleShape(curvature = 3.8f)
val CardSquircleShape: Shape = SquircleShape(curvature = 4.6f)
