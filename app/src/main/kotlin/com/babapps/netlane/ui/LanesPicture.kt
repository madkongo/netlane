package com.babapps.netlane.ui

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.min

/** One light trail: [edge] and [core] are the strand's outside and middle, [glow] the light around it, [rim] a tile's outline. */
private class Light(val edge: Color, val core: Color, val glow: Color) {
    val rim = core.copy(alpha = 0.75f)
}

private val RED = Light(Color(0xFFD63A28), Color(0xFFFFC4A0), Color(0xFFFF462D))
private val DEEP_RED = Light(Color(0xFFA82216), Color(0xFFF0704C), Color(0xFFFF321E))
private val WHITE = Light(Color(0xFFD9A066), Color.White, Color(0xFFFFC27A))
private val AMBER = Light(Color(0xFFB87A3A), Color(0xFFF6DC9C), Color(0xFFFFBE6E))
private val BLUE = Light(Color(0xFF1A56C8), Color(0xFFCFE2FF), Color(0xFF3278FF))
private val AZURE = Light(Color(0xFF1238A0), Color(0xFF5FA0F5), Color(0xFF2864FF))

// The icon's own night background, the same in the light and the dark theme.
private val PANEL_TOP = Color(0xFF262A33)
private val PANEL_BOTTOM = Color(0xFF1A1D24)
private val PANEL_RIM = Color(0x1FFFFFFF)
private val TILE = Color(0xFF2F3440)

private val PANEL_SHAPE = RoundedCornerShape(32.dp)
private val PANEL_HEIGHT = 220.dp
private val TILE_SIZE = 48.dp
private val RIM_WIDTH = 1.5.dp
private val ROW_STEP = 62.dp
private val SIDE_MARGIN = 28.dp
private val MAX_SPREAD = 420.dp
private val LANE_WIDTH = 8.dp
private val RED_SWAY = 26.dp
private const val CURVE_POINTS = 64

/** Three apps, each with its own lane of light to its own server; the blue lane passes under the amber one. */
@Composable
fun LanesPicture(modifier: Modifier = Modifier) {
    // Apps on the reading side, servers on the far side: mirrored for right-to-left languages.
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Spacer(
        modifier.fillMaxWidth().height(PANEL_HEIGHT).clip(PANEL_SHAPE)
            .background(Brush.linearGradient(listOf(PANEL_TOP, PANEL_BOTTOM)))
            .border(1.dp, PANEL_RIM, PANEL_SHAPE)
            .graphicsLayer { if (isRtl) scaleX = -1f }
            .drawWithCache {
                val tile = TILE_SIZE.toPx()
                val reach = min(size.width - 2 * SIDE_MARGIN.toPx(), MAX_SPREAD.toPx()) / 2 - tile / 2
                fun spot(side: Int, row: Int) = Offset(size.width / 2 + side * reach, size.height / 2 + (row - 1) * ROW_STEP.toPx())
                fun lane(from: Int, to: Int, sway: Dp = 0.dp) = strands(laneCurve(spot(-1, from), spot(1, to), sway.toPx()))
                val red = lane(0, 0, RED_SWAY)
                val blue = lane(2, 1)
                val amber = lane(1, 2)
                val redGlow = glowPaints(RED.glow)
                val blueGlow = glowPaints(BLUE.glow)
                val amberGlow = glowPaints(WHITE.glow)
                onDrawBehind {
                    drawLane(red, redGlow, RED, DEEP_RED)
                    drawLane(blue, blueGlow, BLUE, AZURE)
                    drawPath(amber.main, PANEL_BOTTOM.copy(alpha = 0.7f), style = Stroke(LANE_WIDTH.toPx() + 7.dp.toPx()))
                    drawLane(amber, amberGlow, WHITE, AMBER)
                    listOf(RED, WHITE, BLUE).forEachIndexed { row, light ->
                        val center = spot(-1, row)
                        drawTile(center, 14.dp, light)
                        // The marks themselves are not mirrored.
                        scale(if (isRtl) -1f else 1f, 1f, center) { drawGlyph(row, center, light.core) }
                    }
                    listOf(RED, BLUE, WHITE).forEachIndexed { row, light -> drawServer(spot(1, row), light) }
                }
            },
    )
}

private class Strands(val main: Path, val side: Path, val hair: Path)

/** An S-curve between two spots; [sway] bends a level lane up and then down. */
private fun laneCurve(from: Offset, to: Offset, sway: Float): List<Offset> {
    val bend = (to.x - from.x) * 0.5f
    return List(CURVE_POINTS + 1) { i ->
        val t = i / CURVE_POINTS.toFloat()
        val u = 1 - t
        val a = u * u * u
        val b = 3 * u * u * t
        val c = 3 * u * t * t
        val d = t * t * t
        Offset(a * from.x + b * (from.x + bend) + c * (to.x - bend) + d * to.x, (a + b) * from.y + (c + d) * to.y + (c - b) * sway)
    }
}

private fun Density.strands(curve: List<Offset>) =
    Strands(curve.shifted(-4.dp.toPx()), curve.shifted(4.dp.toPx()), curve.shifted(9.dp.toPx()))

/** The curve moved sideways by [distance], keeping the same gap all along it. */
private fun List<Offset>.shifted(distance: Float) = Path().also { path ->
    forEachIndexed { i, p ->
        val before = this[maxOf(0, i - 1)]
        val after = this[minOf(lastIndex, i + 1)]
        val dx = after.x - before.x
        val dy = after.y - before.y
        val length = hypot(dx, dy)
        val x = p.x - dy / length * distance
        val y = p.y + dx / length * distance
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
}

private fun DrawScope.drawLane(lane: Strands, glow: List<Paint>, main: Light, side: Light) {
    drawIntoCanvas { canvas -> glow.forEach { canvas.drawPath(lane.main, it) } }
    drawStrand(lane.main, main, LANE_WIDTH)
    drawStrand(lane.side, side, 3.dp)
    drawStrand(lane.hair, main, 1.dp)
}

/** Light fading out around a strand: a wide soft halo, then a tight bright one. */
private fun Density.glowPaints(color: Color): List<Paint> = listOf(
    Triple(26.dp, 18.dp, 0.30f), Triple(14.dp, 8.dp, 0.38f), Triple(10.dp, 3.dp, 0.5f),
).map { (width, blur, alpha) ->
    Paint().also {
        it.color = color.copy(alpha = alpha)
        it.style = PaintingStyle.Stroke
        it.strokeWidth = width.toPx()
        it.blendMode = BlendMode.Screen
        it.asFrameworkPaint().maskFilter = BlurMaskFilter(blur.toPx(), BlurMaskFilter.Blur.NORMAL)
    }
}

private fun DrawScope.drawStrand(path: Path, light: Light, width: Dp) {
    drawPath(path, light.edge, style = Stroke(width.toPx(), join = StrokeJoin.Round))
    listOf(0.82f to 0.4f, 0.68f to 0.6f, 0.52f to 1f).forEach { (part, alpha) ->
        drawPath(path, light.core.copy(alpha = alpha), style = Stroke(width.toPx() * part, join = StrokeJoin.Round))
    }
}

/** A generic mark per app: play, web, chat. */
private fun DrawScope.drawGlyph(row: Int, center: Offset, color: Color) {
    val line = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val r = 10.dp.toPx()
    when (row) {
        0 -> {
            val play = Path().apply {
                moveTo(center.x - r * 0.55f, center.y - r * 0.8f)
                lineTo(center.x + r * 0.85f, center.y)
                lineTo(center.x - r * 0.55f, center.y + r * 0.8f)
                close()
            }
            drawPath(play, color)
            drawPath(play, color, style = line)
        }
        1 -> {
            drawCircle(color, r, center, style = line)
            drawOval(color, Offset(center.x - r * 0.45f, center.y - r), Size(r * 0.9f, r * 2), style = line)
            drawLine(color, Offset(center.x - r, center.y), Offset(center.x + r, center.y), line.width)
        }
        else -> {
            val bubble = Rect(center.x - r, center.y - r * 0.9f, center.x + r, center.y + r * 0.55f)
            drawRoundRect(color, bubble.topLeft, bubble.size, CornerRadius(r * 0.45f))
            drawPath(
                Path().apply {
                    moveTo(center.x - r * 0.55f, bubble.bottom - 1f)
                    lineTo(center.x - r * 0.55f, center.y + r * 1.1f)
                    lineTo(center.x + r * 0.15f, bubble.bottom - 1f)
                    close()
                },
                color,
            )
        }
    }
}

/** A server: a box of two units, each with a status light. */
private fun DrawScope.drawServer(center: Offset, light: Light) {
    val side = TILE_SIZE.toPx()
    drawTile(center, 9.dp, light)
    drawLine(light.rim, center - Offset(side / 2, 0f), center + Offset(side / 2, 0f), RIM_WIDTH.toPx())
    listOf(-side / 4, side / 4).forEach { dy ->
        val unit = center + Offset(0f, dy)
        drawCircle(light.core, 2.5.dp.toPx(), unit - Offset(13.dp.toPx(), 0f))
        drawLine(light.rim, unit + Offset(3.dp.toPx(), 0f), unit + Offset(14.dp.toPx(), 0f), 2.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.drawTile(center: Offset, corner: Dp, light: Light) {
    val size = Size(TILE_SIZE.toPx(), TILE_SIZE.toPx())
    val topLeft = center - Offset(size.width / 2, size.height / 2)
    val radius = CornerRadius(corner.toPx())
    drawRoundRect(TILE, topLeft, size, radius)
    drawRoundRect(light.glow.copy(alpha = 0.16f), topLeft, size, radius)
    drawRoundRect(light.rim, topLeft, size, radius, style = Stroke(RIM_WIDTH.toPx()))
}
