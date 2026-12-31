package com.babapps.netlane.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.babapps.netlane.R
import com.babapps.netlane.core.model.Lane
import kotlin.math.roundToInt

/** The logo's colours as the app uses them: [line] for frames, [fill] and [text] for labels, [icon] for icons. */
class LaneColors(val line: Color, val fill: Color, val text: Color, val icon: Color = line)

// Icons are a shade deeper than the lines, to stand out on their own fill.
private val LIGHT = mapOf(
    Lane.Ads to LaneColors(Color(0xFFE8573F), Color(0xFFFFE0D9), Color(0xFF8A2614), icon = Color(0xFFD9452C)),
    Lane.Safe to LaneColors(Color(0xFFDDA02F), Color(0xFFFAE7B8), Color(0xFF644200), icon = Color(0xFFA87008)),
    Lane.Open to LaneColors(Color(0xFF3F78E0), Color(0xFFDBE7FF), Color(0xFF113C90)),
)
private val DARK = mapOf(
    Lane.Ads to LaneColors(Color(0xFFF0705A), Color(0xFF53261D), Color(0xFFFFC0B1)),
    Lane.Safe to LaneColors(Color(0xFFEBC26B), Color(0xFF483813), Color(0xFFF6DC9C)),
    Lane.Open to LaneColors(Color(0xFF6FA0F7), Color(0xFF1D3565), Color(0xFFC2D7FF)),
)

/** True while the dark theme shows, whether the app's own colours or the phone's. */
val isDarkTheme: Boolean
    @Composable @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
@ReadOnlyComposable
fun laneColors(lane: Lane): LaneColors {
    val c = MaterialTheme.colorScheme
    return (if (isDarkTheme) DARK else LIGHT)[lane] ?: LaneColors(c.outlineVariant, c.tertiaryContainer, c.onTertiaryContainer)
}

/** Space between framed cards. */
val CARD_GAP = 8.dp
val CARD_CORNER = 20.dp

private val FRAME_WIDTH = 1.5.dp
private val GLOW_REACH = 8.dp
private const val GLOW_RINGS = 6
private const val GLOW_ALPHA = 0.025f
private const val DIM_FRAME = 0.55f

/**
 * A card framed in its server's colour. [isLit] false (Netlane is off) fades the frame. In the dark theme a lit frame also
 * throws a little light: a few see-through rings, which cost far less than a blur on a long list.
 */
@Composable
fun Modifier.laneCard(lane: Lane, isLit: Boolean = true, corner: Dp = CARD_CORNER): Modifier {
    val line = laneColors(lane).line
    val hasColor = lane != Lane.None
    val shape = RoundedCornerShape(corner)
    val glow = if (hasColor && isLit && isDarkTheme) Modifier.drawBehind { drawGlow(line, corner) } else Modifier
    return this.then(glow)
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .border(FRAME_WIDTH, if (hasColor && !isLit) line.copy(alpha = DIM_FRAME) else line, shape)
}

private fun DrawScope.drawGlow(color: Color, corner: Dp) {
    for (ring in 1..GLOW_RINGS) {
        val reach = GLOW_REACH.toPx() * ring / GLOW_RINGS
        drawRoundRect(
            color.copy(alpha = GLOW_ALPHA),
            topLeft = Offset(-reach, -reach),
            size = Size(size.width + reach * 2, size.height + reach * 2),
            cornerRadius = CornerRadius(corner.toPx() + reach),
        )
    }
}

/** What the three colours mean. Wraps in long languages. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LaneKey(modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((lane, text) in listOf(Lane.Ads to R.string.lane_ads, Lane.Safe to R.string.lane_safe, Lane.Open to R.string.lane_open)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Spacer(Modifier.size(14.dp, 6.dp).background(laneColors(lane).line, CircleShape))
                MutedText(stringResource(text))
            }
        }
    }
}

private const val ART_FADE_MS = 450
private val ART_MAX_HEIGHT = 411.dp

/** On a wide screen the Settings button sits where the coral lane is highest, so the picture is lower there. */
private val WIDE_SCREEN = 480.dp
private val ART_WIDE_HEIGHT = 340.dp

/**
 * The logo's lanes, from edge to edge behind [content] and centred on it. Grey while Netlane is off. On a wide screen
 * the lanes get longer, not thicker; right-to-left languages see them mirrored.
 */
@Composable
fun LanesBehind(isOn: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val isDark = isDarkTheme
    val art = ImageBitmap.imageResource(if (isDark) R.drawable.lanes_dark else R.drawable.lanes_light)
    val lit by animateFloatAsState(if (isOn) 1f else 0f, tween(ART_FADE_MS), label = "lanes")
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier.drawBehind {
            val wide = screenWidth.toPx()
            val high = if (screenWidth >= WIDE_SCREEN) ART_WIDE_HEIGHT.toPx() else minOf(wide, ART_MAX_HEIGHT.toPx())
            val offAlpha = if (isDark) 0.32f else 0.45f
            scale(if (isRtl) -1f else 1f, 1f) {
                drawImage(
                    art,
                    dstOffset = IntOffset(((size.width - wide) / 2).roundToInt(), ((size.height - high) / 2).roundToInt()),
                    dstSize = IntSize(wide.roundToInt(), high.roundToInt()),
                    alpha = offAlpha + (1f - offAlpha) * lit,
                    colorFilter = if (lit < 1f) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(lit) }) else null,
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) { content() }
}
