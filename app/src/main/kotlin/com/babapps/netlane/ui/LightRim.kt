package com.babapps.netlane.ui

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The three lanes' light side by side, coral first on the reading side. The power button's rim, straightened out. */
@Composable
@ReadOnlyComposable
fun laneLight(): List<Color> {
    val colors = if (isDarkTheme) {
        listOf(Color(0xFFF0573A), Color(0xFFFF8A6E), Color(0xFFFFD9A0), Color(0xFFFFF3DC), Color(0xFF8DBBFF), Color(0xFF3B7BF5))
    } else {
        listOf(Color(0xFFE8492D), Color(0xFFF4674A), Color(0xFFF5B53E), Color(0xFFF7C766), Color(0xFF6FA6FA), Color(0xFF2F6BE0))
    }
    return if (LocalLayoutDirection.current == LayoutDirection.Rtl) colors.asReversed() else colors
}

/** [laneLight] for the first-run progress bar: deep enough to tell from the empty part, and changing colour between steps. */
@Composable
@ReadOnlyComposable
fun progressLight(): Array<Pair<Float, Color>> {
    val (coral, amber, blue) = if (isDarkTheme) {
        listOf(Color(0xFFF0573A), Color(0xFFFFD9A0), Color(0xFF5C97FF))
    } else {
        listOf(Color(0xFFD9452C), Color(0xFFB07000), Color(0xFF2F6BE0))
    }
    val stops = listOf(0.2f to coral, 0.5f to amber, 0.74f to amber, 0.76f to blue)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return (if (isRtl) stops.asReversed().map { (at, color) -> 1f - at to color } else stops).toTypedArray()
}

private val RIM_WIDTH = 2.dp
private val HALO_BLUR = 9.dp

/** An outline of the lanes' light (or of [colors]), throwing a soft glow of [halo] strength around it. */
@Composable
fun Modifier.lightRim(corner: Dp, halo: Float = 0f, colors: List<Color> = laneLight()): Modifier {
    val light = Brush.horizontalGradient(colors)
    val shape = RoundedCornerShape(corner)
    return this
        .drawWithCache {
            val glow = Paint().apply {
                light.applyTo(size, this, halo)
                asFrameworkPaint().maskFilter = BlurMaskFilter(HALO_BLUR.toPx(), BlurMaskFilter.Blur.NORMAL)
            }
            val r = corner.toPx()
            onDrawBehind { if (halo > 0f) drawIntoCanvas { it.drawRoundRect(0f, 0f, size.width, size.height, r, r, glow) } }
        }
        .border(RIM_WIDTH, light, shape)
        .clip(shape)
}

private const val DISABLED_TEXT = 0.45f

/**
 * The main button everywhere: the power button's body and rim in a pill. [isWide] fills the width, as on the first-run
 * screens. [isDanger] makes it red, for deleting.
 */
@Composable
fun LightButton(
    text: String,
    modifier: Modifier = Modifier,
    isWide: Boolean = true,
    isEnabled: Boolean = true,
    isDanger: Boolean = false,
    onClick: () -> Unit,
) {
    val isDark = isDarkTheme
    val scheme = MaterialTheme.colorScheme
    val body = if (isDark) listOf(Color(0xFF3A3F4C), Color(0xFF1F2229)) else listOf(Color.White, Color(0xFFF1F2F6))
    val rim = when {
        !isEnabled -> listOf(scheme.outlineVariant, scheme.outlineVariant)
        isDanger -> listOf(scheme.error, scheme.error)
        else -> laneLight()
    }
    val halo = if (!isEnabled) 0f else if (isDark) 0.6f else 0.35f
    val height = if (isWide) 56.dp else 48.dp
    Box(
        modifier.let { if (isWide) it.fillMaxWidth() else it }.heightIn(min = height)
            .lightRim(corner = height / 2, halo = halo, colors = rim)
            .background(Brush.verticalGradient(body))
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (isDanger) scheme.error else scheme.onSurface
        Text(
            text,
            color = if (isEnabled) color else color.copy(alpha = DISABLED_TEXT),
            fontSize = if (isWide) 16.sp else 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}
