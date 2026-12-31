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

/** One light trail: [edge] and [core] are the strand's outside and middle, [glow] the light around it, [mark] and [rim] what is drawn on a tile. */
private class Light(val edge: Color, val core: Color, val glow: Color, val mark: Color = core, val rim: Color = core.copy(alpha = 0.75f))

private class Scene(
    val red: Light, val deepRed: Light, val white: Light, val amber: Light, val blue: Light, val azure: Light,
    val panel: List<Color>, val panelRim: Color, val tile: Color,
    /** Light adds up on a dark ground; on a light one it can only tint. */
    val glowMode: BlendMode, val glowStrength: Float,
)

private val NIGHT = Scene(
    red = Light(Color(0xFFD63A28), Color(0xFFFFC4A0), Color(0xFFFF462D)),
    deepRed = Light(Color(0xFFA82216), Color(0xFFF0704C), Color(0xFFFF321E)),
    white = Light(Color(0xFFD9A066), Color.White, Color(0xFFFFC27A)),
    amber = Light(Color(0xFFB87A3A), Color(0xFFF6DC9C), Color(0xFFFFBE6E)),
    blue = Light(Color(0xFF1A56C8), Color(0xFFCFE2FF), Color(0xFF3278FF)),
    azure = Light(Color(0xFF1238A0), Color(0xFF5FA0F5), Color(0xFF2864FF)),
    panel = listOf(Color(0xFF262A33), Color(0xFF1A1D24)), panelRim = Color(0x1FFFFFFF), tile = Color(0xFF2F3440),
    glowMode = BlendMode.Screen, glowStrength = 1f,
)

/** The same colours as the lanes on Home in the light theme. */
private val DAY = Scene(
    red = dayLight(edge = 0xFFEE4F32, core = 0xFFFFC2AE, mark = 0xFFE8492D),
    deepRed = dayLight(edge = 0xFFEC4A2E, core = 0xFFF4674A, mark = 0xFFE8492D),
    white = dayLight(edge = 0xFFF4B03A, core = 0xFFFFFCF0, mark = 0xFFDD9420),
    amber = dayLight(edge = 0xFFF0A92F, core = 0xFFF9C452, mark = 0xFFDD9420),
    blue = dayLight(edge = 0xFF2F6FF2, core = 0xFFD3ECFF, mark = 0xFF2F6BE0),
    azure = dayLight(edge = 0xFF2F6FF0, core = 0xFF4C8DF5, mark = 0xFF2F6BE0),
    panel = listOf(Color.White, Color(0xFFFAFBFC)), panelRim = Color(0x14000000), tile = Color.White,
    glowMode = BlendMode.SrcOver, glowStrength = 0.4f,
)

private fun dayLight(edge: Long, core: Long, mark: Long) = Light(Color(edge), Color(core), glow = Color(edge), mark = Color(mark), rim = Color(mark))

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
    val scene = if (isDarkTheme) NIGHT else DAY
    Spacer(
        modifier.fillMaxWidth().height(PANEL_HEIGHT).clip(PANEL_SHAPE)
            .background(Brush.linearGradient(scene.panel))
            .border(1.dp, scene.panelRim, PANEL_SHAPE)
            .graphicsLayer { if (isRtl) scaleX = -1f }
            .drawWithCache {
                val tile = TILE_SIZE.toPx()
                val reach = min(size.width - 2 * SIDE_MARGIN.toPx(), MAX_SPREAD.toPx()) / 2 - tile / 2
                fun spot(side: Int, row: Int) = Offset(size.width / 2 + side * reach, size.height / 2 + (row - 1) * ROW_STEP.toPx())
                fun lane(from: Int, to: Int, sway: Dp = 0.dp) = strands(laneCurve(spot(-1, from), spot(1, to), sway.toPx()))
                val red = lane(0, 0, RED_SWAY)
                val blue = lane(2, 1)
                val amber = lane(1, 2)
                val redGlow = glowPaints(scene, scene.red.glow)
                val blueGlow = glowPaints(scene, scene.blue.glow)
                val amberGlow = glowPaints(scene, scene.white.glow)
                onDrawBehind {
                    drawLane(red, redGlow, scene.red, scene.deepRed)
                    drawLane(blue, blueGlow, scene.blue, scene.azure)
                    drawPath(amber.main, scene.panel.last().copy(alpha = 0.7f), style = Stroke(LANE_WIDTH.toPx() + 7.dp.toPx()))
                    drawLane(amber, amberGlow, scene.white, scene.amber)
                    listOf(scene.red, scene.white, scene.blue).forEachIndexed { row, light ->
                        val center = spot(-1, row)
                        drawTile(center, 14.dp, light, scene.tile)
                        // The marks themselves are not mirrored.
                        scale(if (isRtl) -1f else 1f, 1f, center) { drawGlyph(row, center, light.mark) }
                    }
                    listOf(scene.red, scene.blue, scene.white).forEachIndexed { row, light -> drawServer(spot(1, row), light, scene.tile) }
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
private fun Density.glowPaints(scene: Scene, color: Color): List<Paint> = listOf(
    Triple(26.dp, 18.dp, 0.30f), Triple(14.dp, 8.dp, 0.38f), Triple(10.dp, 3.dp, 0.5f),
).map { (width, blur, alpha) ->
    Paint().also {
        it.color = color.copy(alpha = alpha * scene.glowStrength)
        it.style = PaintingStyle.Stroke
        it.strokeWidth = width.toPx()
        it.blendMode = scene.glowMode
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
private fun DrawScope.drawServer(center: Offset, light: Light, tile: Color) {
    val side = TILE_SIZE.toPx()
    drawTile(center, 9.dp, light, tile)
    drawLine(light.rim, center - Offset(side / 2, 0f), center + Offset(side / 2, 0f), RIM_WIDTH.toPx())
    listOf(-side / 4, side / 4).forEach { dy ->
        val unit = center + Offset(0f, dy)
        drawCircle(light.mark, 2.5.dp.toPx(), unit - Offset(13.dp.toPx(), 0f))
        drawLine(light.rim, unit + Offset(3.dp.toPx(), 0f), unit + Offset(14.dp.toPx(), 0f), 2.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.drawTile(center: Offset, corner: Dp, light: Light, tile: Color) {
    val size = Size(TILE_SIZE.toPx(), TILE_SIZE.toPx())
    val topLeft = center - Offset(size.width / 2, size.height / 2)
    val radius = CornerRadius(corner.toPx())
    drawRoundRect(tile, topLeft, size, radius)
    drawRoundRect(light.glow.copy(alpha = 0.16f), topLeft, size, radius)
    drawRoundRect(light.rim, topLeft, size, radius, style = Stroke(RIM_WIDTH.toPx()))
}
