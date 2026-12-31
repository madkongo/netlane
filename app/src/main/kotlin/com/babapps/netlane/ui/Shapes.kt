package com.babapps.netlane.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val LOBES = 9
private const val DEPTH = 0.035f
private const val STEPS = 360

/** Material 3 Expressive "cookie", turned by [degrees]: a circle with soft scalloped edges, used for the power button. */
fun cookiePath(center: Offset, radius: Float, degrees: Float): Path {
    val turned = degrees * PI / 180
    return Path().apply {
        for (step in 0..STEPS) {
            val angle = 2 * PI * step / STEPS
            val r = radius * (1 - DEPTH + DEPTH * cos(LOBES * (angle - turned))).toFloat()
            val x = center.x + r * cos(angle).toFloat()
            val y = center.y + r * sin(angle).toFloat()
            if (step == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}
