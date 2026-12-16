package app.jar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.LocalHazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The ground plus the coloured shapes that glass panes frost over. [shapes] are drawn under the panes and blurred by them;
 * [content] sits on top. A pane only frosts when a shape is behind it; plain text never goes over one.
 */
@Composable
fun Backdrop(shapes: @Composable BoxScope.() -> Unit, content: @Composable BoxScope.() -> Unit) {
    val haze = rememberHazeState()
    Box(Modifier.fillMaxSize().background(Jar.colors.ground)) {
        Box(Modifier.fillMaxSize().hazeSource(haze), content = shapes)
        CompositionLocalProvider(LocalHazeState provides haze) { Box(Modifier.fillMaxSize(), content = content) }
    }
}

@Composable
fun BoxScope.Sun(modifier: Modifier = Modifier, diameter: Dp = SunSize) =
    Box(modifier.size(diameter).background(Jar.colors.mustard, CircleShape))

/** The canvas blob: border-radius 55% 45% 60% 40% / 65% 55% 45% 35%, tilted. */
private val BoomerangShape = GenericShape { size, _ ->
    val w = size.width; val h = size.height
    addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(0.55f * w, 0.65f * h), CornerRadius(0.45f * w, 0.55f * h), CornerRadius(0.60f * w, 0.45f * h), CornerRadius(0.40f * w, 0.35f * h)))
}

@Composable
fun BoxScope.Boomerang(modifier: Modifier = Modifier) =
    Box(modifier.size(BoomerangWidth, BoomerangHeight).rotate(-12f).background(Jar.colors.teal, BoomerangShape))

@Composable
fun BoxScope.Arch(modifier: Modifier = Modifier) =
    Box(modifier.size(ArchWidth, ArchWidth / 2).background(Jar.colors.terracotta, GenericShape { size, _ ->
        val r = CornerRadius(size.width / 2)
        addRoundRect(RoundRect(0f, 0f, size.width, size.height, r, r, CornerRadius.Zero, CornerRadius.Zero))
    }))

@Composable
fun BoxScope.Starburst(modifier: Modifier = Modifier) {
    val ink = Jar.colors.ink
    Canvas(modifier.size(StarburstSize)) {
        val c = center; val r = size.minDimension / 2; val w = 1.6f * size.minDimension / 80f
        for (a in listOf(0f, 45f, 90f, 135f)) {
            val rad = a * PI.toFloat() / 180f
            val d = Offset(cos(rad), sin(rad)) * (r * 0.85f)
            drawLine(ink, c - d, c + d, w.coerceAtLeast(1.5f), StrokeCap.Round)
        }
        drawCircle(ink, r * 0.1f, c)
    }
}

/** The sun's rays: 24 wedges of 5 degrees, one every 15, as wide as the space given. Decorative and static. */
@Composable
fun BoxScope.Rays() {
    val color = Jar.colors.mustard.copy(alpha = 0.28f)
    Canvas(Modifier.matchParentSize().clearAndSetSemantics { }) {
        val d = size.minDimension
        for (i in 0 until 24) drawArc(color, startAngle = i * 15f - 90f, sweepAngle = 5f, useCenter = true, topLeft = center - Offset(d / 2, d / 2), size = Size(d, d))
    }
}

private val SunSize = 330.dp
private val BoomerangWidth = 300.dp
private val BoomerangHeight = 170.dp
private val ArchWidth = 170.dp
private val StarburstSize = 56.dp

/** The sign-in picture's shapes, in a box as big as the jar: the sun behind it, boomerang and arch low at the sides, starburst top right. */
@Composable
fun BoxScope.WelcomeShapes() {
    Boomerang(Modifier.align(Alignment.BottomStart).offset(x = (-124).dp, y = (-30).dp))
    Arch(Modifier.align(Alignment.BottomEnd).offset(x = 54.dp))
    Sun(Modifier.align(Alignment.BottomCenter), diameter = 280.dp)
    Starburst(Modifier.align(Alignment.TopEnd))
}

/** The one sun cut by the top right corner. It goes up with the page's [scroll], so no words ever pass over it. */
@Composable
fun BoxScope.CornerSun(scroll: ScrollState? = null) =
    Sun(Modifier.align(Alignment.TopEnd).offset { IntOffset(96.dp.roundToPx(), (-110).dp.roundToPx() - (scroll?.value ?: 0)) }, diameter = 210.dp)
