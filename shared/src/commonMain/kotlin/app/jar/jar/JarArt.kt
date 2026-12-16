package app.jar.jar

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.jar.ui.theme.JarArtColors
import app.jar.ui.theme.LocalMotion
import app.jar.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import app.jar.ui.theme.Jar as Theme
import kotlin.time.Instant

private const val BODY = "M52 74C52 86 28 90 28 110L28 240C28 258 60 266 110 266C160 266 192 258 192 240L192 110C192 90 168 86 168 74Z"
private const val RIBS = "M56 36v22M64 36v23M72 36v24M80 36v24M88 36v25M96 36v25M104 36v25M112 36v25M120 36v25M128 36v25M136 36v24M144 36v24M152 36v23M160 36v22M166 36v21"
private val PIVOT = Offset(110f, 266f)

/** A note's resting place in the 220 x 290 jar: x, y, tilt, and its paper (an index into folds, or ROLL). */
private class Slot(val x: Float, val y: Float, val tilt: Float, val paper: Int)

private const val ROLL = -1
private val Slots = listOf(
    Slot(44f, 240f, -8f, 0), Slot(86f, 244f, 6f, 1), Slot(128f, 238f, -4f, 0), Slot(166f, 242f, 10f, ROLL),
    Slot(54f, 222f, 12f, 2), Slot(98f, 224f, -10f, 0), Slot(140f, 220f, 5f, 3),
    Slot(40f, 204f, -14f, ROLL), Slot(78f, 202f, 8f, 0), Slot(118f, 204f, -6f, 1), Slot(156f, 200f, 14f, 0),
    Slot(60f, 184f, -4f, 3), Slot(102f, 182f, 10f, 2), Slot(144f, 184f, -12f, 0),
    Slot(46f, 164f, 6f, 1), Slot(86f, 162f, -8f, 0), Slot(126f, 164f, 4f, ROLL), Slot(162f, 160f, -10f, 3),
    Slot(64f, 144f, 10f, 0), Slot(108f, 142f, -6f, 2), Slot(148f, 144f, 8f, 0),
    Slot(50f, 124f, -6f, 3), Slot(94f, 122f, 8f, 1), Slot(136f, 124f, -10f, 0),
    Slot(70f, 104f, 6f, 0), Slot(116f, 102f, -8f, 2), Slot(154f, 106f, 12f, ROLL),
)

private const val TAG_TEXT_WIDTH = 36
private const val TAG_TEXT_X = 12f
private const val TAG_H = 30f
private const val TAG_TEXT_HEIGHT = 26

/**
 * The tag's text laid out inside the 36 x 26 units after the hole, ignoring the phone's font scale: 9 units down to 7,
 * at most 2 lines (wrapping at spaces, never inside a word), ellipsized only if it still does not fit at 7.
 */
fun fitTag(measurer: TextMeasurer, tag: String, style: TextStyle, density: Float): TextLayoutResult {
    val fixed = Density(density, 1f)
    fun lay(size: Float, constraints: Constraints) = measurer.measure(
        tag, style.copy(fontSize = (size / density).sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.sp),
        overflow = TextOverflow.Ellipsis, maxLines = 2, constraints = constraints, density = fixed,
    )
    fun wordsFit(size: Float) = tag.split(' ').all { w -> measurer.measure(w, style.copy(fontSize = (size / density).sp, letterSpacing = 0.sp), density = fixed).size.width <= TAG_TEXT_WIDTH }
    val tight = Constraints(maxWidth = TAG_TEXT_WIDTH)
    return generateSequence(9f) { it - .5f }.takeWhile { it >= 7f }
        .filter { wordsFit(it) }.map { lay(it, tight) }
        .firstOrNull { !it.hasVisualOverflow && it.size.height <= TAG_TEXT_HEIGHT } ?: lay(7f, tight)
}

/** The number of paper slots in the jar; a full jar is [level] 1. */
const val JAR_SLOTS = 27

/** How full a jar with [notes] in it looks. 1 is a full jar. */
fun jarLevel(notes: Int) = (notes / JAR_SLOTS.toFloat()).coerceAtMost(1f)

/** How full the small jar of a list looks: as on the jar's own screen, which for an opened one shows the notes to read. */
fun HomeJar.level(now: Instant): Float = when {
    isOpened(now) -> jarLevel(openedCount)
    sealedCount != null -> jarLevel(sealedCount)
    // Saved by an older version, until the list is read again: by who added this week.
    memberCount <= 1 && myLastNote == null && !myDropped -> 0f
    else -> 0.1f + 0.5f * droppedCount / memberCount.coerceAtLeast(1)
}

/**
 * The sealed jar: glass body, ribbed brass lid, twine and a tag, with [level] (0..1) of folded and rolled notes inside.
 * When [level] rises while on screen the new note drops in: it falls and arcs in, the jar squashes [Motion.SQUASH] on
 * landing and wobbles [Motion.WOBBLE_DEGREES], on the motion spec's timing (a snap under reduce motion).
 * Never draws any note text: only paper.
 */
@Composable
fun JarArt(level: Float, tag: String, description: String, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    val art = Theme.colors.art
    val ink = Theme.colors.ink
    val mustard = Theme.colors.mustard
    val measurer = rememberTextMeasurer()
    val tagStyle = Theme.type.label
    val density = LocalDensity.current.density
    // Laid out once per tag, not on every animation frame.
    val tagText = remember(tag, density, tagStyle, ink) { if (tag.isBlank()) null else fitTag(measurer, tag, tagStyle.copy(color = ink), density) }
    val body = remember { PathParser().parsePathString(BODY).toPath() }
    val count = (level.coerceIn(0f, 1f) * JAR_SLOTS).roundToInt()
    var settled by remember { mutableIntStateOf(count) }
    val drop = remember { Animatable(1f) }
    LaunchedEffect(count) {
        if (count > settled) { drop.snapTo(0f); drop.animateTo(1f, motion.noteDrop) }
        settled = count
    }
    val dropping = count > settled
    val p = if (dropping) drop.value else 1f
    Canvas(modifier.aspectRatio(220f / 290f).semantics { contentDescription = description }) {
        // Landing at 85% of the drop: squash there, then wobble out.
        val land = (1f - abs(p - 0.85f) / 0.15f).coerceAtLeast(0f)
        val t = ((p - 0.85f) / 0.15f).coerceIn(0f, 1f)
        val wobble = if (p < 0.85f) 0f else Motion.WOBBLE_DEGREES * sin(t * 2f * PI.toFloat()) * (1f - t)
        scale(size.width / 220f, pivot = Offset.Zero) {
            scale(1f + Motion.SQUASH * land / 2f, 1f - Motion.SQUASH * land, PIVOT) {
                rotate(wobble, PIVOT) {
                    drawJar(art, ink, mustard, body, tagText, if (dropping) count - 1 else count, if (dropping) Slots[count - 1] else null, p, wobble)
                }
            }
        }
    }
}

private fun DrawScope.drawJar(
    art: JarArtColors, ink: Color, mustard: Color, body: androidx.compose.ui.graphics.Path, tagText: TextLayoutResult?,
     resting: Int, falling: Slot?, p: Float, wobble: Float,
) {
    val white = Color.White
    drawOval(Brush.radialGradient(listOf(ink.copy(alpha = .32f), Color.Transparent), Offset(110f, 272f), 92f), Offset(18f, 261f), Size(184f, 22f))
    drawOval(mustard.copy(alpha = .18f), Offset(78f, 267f), Size(96f, 10f))
    drawPath(body, Brush.horizontalGradient(0f to art.glassEdgeBack, .16f to art.glassMidBack, .84f to art.glassMidBack, 1f to art.glassEdgeBack, startX = 28f, endX = 192f))
    drawOval(white.copy(alpha = .22f), Offset(34f, 243f), Size(152f, 18f))

    clipPath(body) {
        Slots.take(resting).forEach { s -> placed(s) { paper(art, s.paper) } }
        if (falling != null) {
            // Falls from above the lid and arcs in from the left; fades in over the first 45%.
            val k = 1f - p
            withTransform({ translate(falling.x - 24f * k * k, falling.y - 150f * k); rotate(falling.tilt - 28f * k, Offset.Zero) }) {
                paper(art, 2, alpha = (p / 0.45f).coerceAtMost(1f))
            }
        }
    }

    drawPath(body, Brush.horizontalGradient(0f to art.glassEdgeFront, .07f to art.glassMidFront, .93f to art.glassMidFront, 1f to art.glassEdgeFront, startX = 28f, endX = 192f))
    drawPath(body, art.glassOutline, style = Stroke(1.4f))
    val rim = Stroke(2f)
    drawPath(PathParser().parsePathString("M30 238C32 254 62 262 110 262C158 262 188 254 190 238").toPath(), white.copy(alpha = .55f), style = rim)
    drawPath(PathParser().parsePathString("M34 244C40 256 70 260 110 260").toPath(), art.glassOutline.copy(alpha = art.glassOutline.alpha * .55f), style = Stroke(3f))
    drawRoundRect(white.copy(alpha = .62f), Offset(38f, 104f), Size(7f, 138f), CornerRadius(3.5f))
    drawRoundRect(white.copy(alpha = .4f), Offset(50f, 116f), Size(2.5f, 80f), CornerRadius(1.25f))
    drawRoundRect(white.copy(alpha = .32f), Offset(174f, 112f), Size(4f, 118f), CornerRadius(2f))
    drawPath(PathParser().parsePathString("M40 98C46 90 58 88 64 86").toPath(), white.copy(alpha = .7f), style = Stroke(3f, cap = StrokeCap.Round))

    // Neck, then the ribbed lid.
    drawPath(PathParser().parsePathString("M52 60V76M168 60V76").toPath(), art.glassOutline, style = Stroke(1.4f))
    drawPath(PathParser().parsePathString("M53 66Q110 73 167 66").toPath(), white.copy(alpha = .6f), style = rim)
    drawPath(PathParser().parsePathString("M53 71Q110 78 167 71").toPath(), art.glassOutline.copy(alpha = art.glassOutline.alpha * .6f), style = Stroke(1.4f))
    val lidStops = listOf(0f, .18f, .34f, .55f, .8f, 1f).zip(art.lid)
    drawPath(PathParser().parsePathString("M48 34V56A62 9 0 0 0 172 56V34Z").toPath(), Brush.horizontalGradient(*lidStops.toTypedArray(), startX = 48f, endX = 172f))
    drawPath(PathParser().parsePathString(RIBS).toPath(), ink.copy(alpha = .16f), style = Stroke(1f))
    drawOval(Brush.radialGradient(listOf(art.lidTopLight, art.lidTopShade), Offset(97.6f, 31.3f), 62f), Offset(48f, 25f), Size(124f, 18f))
    drawOval(art.lidRing, Offset(60f, 28f), Size(100f, 12f), style = Stroke(1f))

    // Twine, then the tag, which swings a little with the wobble.
    val twine = PathParser().parsePathString("M50 78Q110 90 170 78").toPath()
    drawPath(twine, art.twine, style = Stroke(3f))
    drawPath(twine, art.twineDash, style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.5f, 3f))))
    drawPath(PathParser().parsePathString("M160 81C160 90 156 96 152 100").toPath(), art.twine, style = Stroke(1.6f))
    withTransform({ translate(146f, 97f); rotate(9f + wobble * 3f, Offset.Zero) }) {
        drawRoundRect(art.tagPaper, Offset.Zero, Size(52f, 30f), CornerRadius(3f))
        drawRoundRect(art.tagEdge, Offset.Zero, Size(52f, 30f), CornerRadius(3f), style = Stroke(1f))
        drawCircle(art.twine, 2.2f, Offset(7f, 7f), style = Stroke(1.2f))
        if (tagText != null) drawText(tagText, topLeft = Offset(TAG_TEXT_X, (TAG_H - tagText.size.height) / 2f))
    }
}

private fun DrawScope.placed(s: Slot, draw: DrawScope.() -> Unit) =
    withTransform({ translate(s.x, s.y); rotate(s.tilt, Offset.Zero) }) { draw() }

/** One note, centred on the origin: a folded sheet (with its crease) or a rolled one. */
private fun DrawScope.paper(art: JarArtColors, paper: Int, alpha: Float = 1f) {
    if (paper == ROLL) {
        val (a, b, c) = art.roll
        drawRoundRect(Brush.verticalGradient(0f to a, .35f to b, 1f to c, startY = -6f, endY = 6f), Offset(-20f, -6f), Size(40f, 12f), CornerRadius(6f), alpha = alpha)
        drawOval(art.rollEnd, Offset(16.5f, -6f), Size(5f, 12f), alpha = alpha)
    } else {
        val c = art.folds[paper]
        drawRoundRect(Brush.horizontalGradient(0f to c[0], .49f to c[1], .5f to c[2], 1f to c[3], startX = -22f, endX = 22f), Offset(-22f, -13f), Size(44f, 26f), CornerRadius(1.5f), alpha = alpha)
        drawLine(Color.Black.copy(alpha = .12f * alpha), Offset(0f, -13f), Offset(0f, 13f), 0.8f)
    }
}
