package com.babapps.netlane.ui

import androidx.compose.ui.MotionDurationScale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.babapps.netlane.R
import kotlinx.coroutines.delay

private val BUTTON = 168.dp
private val BUTTON_WITH_ARC = 184.dp
private val RIM = 3.5.dp
private val HALO_BLUR = 12.dp
private val SHADOW_BLUR = 13.dp
private val ICON_BLUR = 8.dp
private val SHADOW_DROP = 6.dp
private const val LIGHT_MS = 450
private const val SPIN_MS = 18_000
private const val SPIN_STEP_MS = 50L // 20 fps
private const val ARC_MS = 1_000
private const val ARC_SWEEP = 90f
private const val FULL_TURN = 360f

/** The button's own colours, so it stays part of the lanes' picture with the phone's colours too. */
private class ButtonLook(
    val body: List<Color>,
    val rimOff: Color,
    val iconOn: Color,
    val iconOff: Color,
    val iconGlow: Color?,
    val shadow: Color,
    val haloAlpha: Float,
    /** Degrees clockwise from the top, with the colour of the lane that meets the button there. */
    val rim: List<Pair<Float, Color>>,
)

private val DARK_LOOK = ButtonLook(
    body = listOf(Color(0xFF4A505E), Color(0xFF2B2F39), Color(0xFF1B1E25)),
    rimOff = Color(0xFF4A505E), iconOn = Color(0xFFFFFBF0), iconOff = Color(0xFF9AA0AD), iconGlow = Color(0xFFFFD9A0),
    shadow = Color.Black.copy(alpha = 0.6f), haloAlpha = 0.75f,
    rim = listOf(
        0f to Color(0xFFFF8A6E), 45f to Color(0xFFF0573A), 72f to Color(0xFFFFD9A0), 82f to Color(0xFFFFF3DC),
        100f to Color(0xFF8DBBFF), 140f to Color(0xFF3B7BF5), 200f to Color(0xFF2F6BE0), 236f to Color(0xFF6FA8FF),
        252f to Color(0xFFFFF3DC), 262f to Color(0xFFFFC98A), 280f to Color(0xFFF0573A), 360f to Color(0xFFFF8A6E),
    ),
)
private val LIGHT_LOOK = ButtonLook(
    body = listOf(Color.White, Color(0xFFFBFBFD), Color(0xFFE6E8EE)),
    rimOff = Color(0xFFC6C9D1), iconOn = Color(0xFF22252E), iconOff = Color(0xFF7D828E), iconGlow = null,
    shadow = Color(0xFF3A4257).copy(alpha = 0.24f), haloAlpha = 0.42f,
    rim = listOf(
        0f to Color(0xFFF4674A), 45f to Color(0xFFE8492D), 74f to Color(0xFFF5B53E), 84f to Color(0xFFF7C766),
        102f to Color(0xFF6FA6FA), 140f to Color(0xFF2F6FF2), 200f to Color(0xFF2F6BE0), 236f to Color(0xFF4C8DF5),
        251f to Color(0xFFF7C766), 262f to Color(0xFFF5B53E), 280f to Color(0xFFE8492D), 360f to Color(0xFFF4674A),
    ),
)

/**
 * The on/off button with its state under it. The lanes' light runs round its scalloped edge while Netlane is on: the edge
 * turns once every [SPIN_MS], the colours stay where their lanes meet it. An arc spins round it while the tunnel starts.
 */
@Composable
fun PowerButton(running: Boolean, paused: Boolean, connecting: Boolean, onToggle: (Boolean) -> Unit) {
    val description = stringResource(
        when {
            running -> R.string.home_power_on_desc
            paused -> R.string.home_power_paused_desc
            else -> R.string.home_power_off_desc
        },
    )
    val look = if (isDarkTheme) DARK_LOOK else LIGHT_LOOK
    val lit by animateFloatAsState(if (running) 1f else 0f, tween(LIGHT_MS), label = "light")
    // Room above for the coral lane to pass under the title row.
    Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LanesBehind(isOn = running, Modifier.size(BUTTON_WITH_ARC)) {
            Box(contentAlignment = Alignment.Center) {
                ButtonBody(look, running) { lit }
                Box(
                    Modifier.size(BUTTON).clip(CircleShape)
                        .clickable(role = Role.Button) { onToggle(!running) }
                        .semantics { contentDescription = description },
                )
                PowerIcon(look) { lit }
                if (connecting && !running) ConnectingArc(MaterialTheme.colorScheme.primary)
            }
        }
        Text(
            stringResource(
                when {
                    running -> R.string.home_state_on
                    paused -> R.string.home_state_paused
                    connecting -> R.string.home_state_connecting
                    else -> R.string.home_state_off
                },
            ),
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun ButtonBody(look: ButtonLook, running: Boolean, lit: () -> Float) {
    // Turns only while on; switching off leaves the edge where it stopped, and it resumes from there.
    // Stepped, not every frame: at 20°/s it looks the same and costs a third of the work.
    var angle by remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(running, lifecycle) {
        val isMotionOff = coroutineContext[MotionDurationScale]?.scaleFactor == 0f // "Remove animations"
        if (!running || isMotionOff) return@LaunchedEffect
        // Nothing to turn while the app isn't on screen.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(SPIN_STEP_MS)
                angle = (angle + FULL_TURN * SPIN_STEP_MS / SPIN_MS) % FULL_TURN
            }
        }
    }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val mirrored = Modifier.graphicsLayer { scaleX = if (isRtl) -1f else 1f } // like the lanes behind it
    // The soft light and shadow never move, so they sit in a layer of their own.
    Box(
        mirrored.size(BUTTON).drawWithCache {
            val rim = rimBrush(look, size.center)
            val radius = size.minDimension / 2 * 0.97f
            val shadow = blurred(SHADOW_BLUR.toPx()).apply { color = look.shadow }
            val halo = blurred(HALO_BLUR.toPx()).apply { rim.applyTo(size, this, 1f) }
            onDrawBehind {
                drawIntoCanvas {
                    it.drawCircle(size.center + Offset(0f, SHADOW_DROP.toPx()), radius, shadow)
                    halo.alpha = look.haloAlpha * lit()
                    if (lit() > 0f) it.drawCircle(size.center, radius, halo)
                }
            }
        },
    )
    Box(
        mirrored.size(BUTTON).drawWithCache {
            val rim = rimBrush(look, size.center)
            val radius = size.minDimension / 2
            val body = Brush.radialGradient(0f to look.body[0], 0.46f to look.body[1], 1f to look.body[2], center = Offset(size.width / 2, size.height * 0.15f), radius = radius * 1.7f)
            onDrawBehind {
                val edge = cookiePath(size.center, radius, angle)
                drawPath(edge, look.rimOff)
                if (lit() > 0f) drawPath(edge, rim, alpha = lit())
                drawPath(cookiePath(size.center, radius - RIM.toPx(), angle), body)
            }
        },
    )
}

private fun blurred(reach: Float) = Paint().apply {
    isAntiAlias = true
    asFrameworkPaint().maskFilter = BlurMaskFilter(reach, BlurMaskFilter.Blur.NORMAL)
}

/** The rim's colours as a sweep; Android starts a sweep at three o'clock, [ButtonLook.rim] at twelve. */
private fun rimBrush(look: ButtonLook, center: Offset): Brush {
    val steps = 72
    return Brush.sweepGradient(List(steps + 1) { colourAt(look.rim, (it * FULL_TURN / steps + 90f) % FULL_TURN) }, center)
}

private fun colourAt(rim: List<Pair<Float, Color>>, degrees: Float): Color {
    val after = rim.indexOfFirst { it.first >= degrees }.coerceAtLeast(1)
    val (from, a) = rim[after - 1]
    val (to, b) = rim[after]
    return lerp(a, b, (degrees - from) / (to - from))
}

/** The power sign, drawn here so it can glow like the lanes. */
@Composable
private fun PowerIcon(look: ButtonLook, lit: () -> Float) {
    Spacer(
        Modifier.size(64.dp).drawWithCache {
            val r = 25.dp.toPx()
            val middle = size.center + Offset(0f, 2.dp.toPx())
            val sign = Path().apply {
                arcTo(Rect(middle, r), -50f, 280f, true)
                moveTo(middle.x, middle.y - r - 2.dp.toPx())
                lineTo(middle.x, middle.y - 3.dp.toPx())
            }
            val line = Stroke(5.6.dp.toPx(), cap = StrokeCap.Round)
            val glow = look.iconGlow?.let { colour ->
                blurred(ICON_BLUR.toPx()).apply {
                    color = colour
                    style = PaintingStyle.Stroke
                    strokeWidth = 9.dp.toPx()
                    strokeCap = StrokeCap.Round
                }
            }
            onDrawBehind {
                if (glow != null && lit() > 0f) {
                    glow.alpha = 0.9f * lit()
                    drawIntoCanvas { it.drawPath(sign, glow) }
                }
                drawPath(sign, lerp(look.iconOff, look.iconOn, lit()), style = line)
            }
        },
    )
}

/** Thin arc running round the button while the tunnel starts. */
@Composable
private fun ConnectingArc(color: Color) {
    val spin = rememberInfiniteTransition(label = "connecting")
    val start by spin.animateFloat(0f, FULL_TURN, infiniteRepeatable(tween(ARC_MS, easing = LinearEasing)), label = "arc")
    Canvas(Modifier.size(BUTTON_WITH_ARC)) {
        val stroke = 4.dp.toPx()
        drawArc(
            color,
            startAngle = start,
            sweepAngle = ARC_SWEEP,
            useCenter = false,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}
