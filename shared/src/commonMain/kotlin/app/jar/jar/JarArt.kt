package app.jar.jar

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.LocalMotion
import app.jar.ui.theme.Motion
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.charm_flower
import jar.shared.generated.resources.charm_heart
import jar.shared.generated.resources.charm_moon
import jar.shared.generated.resources.charm_star
import jar.shared.generated.resources.jar_0
import jar.shared.generated.resources.jar_1
import jar.shared.generated.resources.jar_2
import jar.shared.generated.resources.jar_3
import jar.shared.generated.resources.jar_4
import jar.shared.generated.resources.jar_5
import jar.shared.generated.resources.ribbon_gold
import jar.shared.generated.resources.ribbon_lilac
import jar.shared.generated.resources.ribbon_mint
import jar.shared.generated.resources.ribbon_rose
import jar.shared.generated.resources.ribbon_sky
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.time.Instant
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** A jar's ribbon and charm: each jar has its own, the same on every phone, so it is worked out from its [id] and never stored. */
enum class Ribbon(val picture: DrawableResource) {
    Rose(Res.drawable.ribbon_rose), Gold(Res.drawable.ribbon_gold), Mint(Res.drawable.ribbon_mint), Lilac(Res.drawable.ribbon_lilac), Sky(Res.drawable.ribbon_sky)
}

enum class Charm(val picture: DrawableResource) {
    Star(Res.drawable.charm_star), Heart(Res.drawable.charm_heart), Moon(Res.drawable.charm_moon), Flower(Res.drawable.charm_flower)
}

data class JarLook(val ribbon: Ribbon = Ribbon.Rose, val charm: Charm = Charm.Star)

fun jarLook(id: String): JarLook {
    val n = id.fold(7) { h, c -> (h * 31 + c.code) and 0xFFFFFF }
    return JarLook(Ribbon.entries[n % Ribbon.entries.size], Charm.entries[n / Ribbon.entries.size % Charm.entries.size])
}

private val Fills = listOf(Res.drawable.jar_0, Res.drawable.jar_1, Res.drawable.jar_2, Res.drawable.jar_3, Res.drawable.jar_4, Res.drawable.jar_5)

/** Which of the six pictures a jar with [memories] in it gets, from empty (0) to packed with flowers (5). */
fun jarStage(memories: Int): Int = when {
    memories <= 0 -> 0
    memories <= 3 -> 1
    memories <= 8 -> 2
    memories <= 15 -> 3
    memories <= 25 -> 4
    else -> 5
}

/** How many memories a jar in a list shows: as on its own page, which for an opened one is what there is to read. */
fun HomeJar.memoriesInside(now: Instant): Int = when {
    isOpened(now) -> openedCount
    // A list saved by an older version, until it is read again: who added this week.
    else -> sealedCount ?: droppedCount
}

/**
 * A glass jar with [memories] in it. When [memories] goes up while it is on screen, a letter drops in: it falls from above,
 * the jar squashes [Motion.SQUASH] and wobbles [Motion.WOBBLE_DEGREES]; with reduced motion it just fills.
 * An empty [description] leaves it out for screen readers.
 */
@Composable
fun JarPicture(memories: Int, look: JarLook, description: String, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    var settled by remember { mutableIntStateOf(memories) }
    val drop = remember { Animatable(1f) }
    LaunchedEffect(memories) {
        if (memories > settled) { drop.snapTo(0f); drop.animateTo(1f, motion.noteDrop) }
        settled = memories
    }
    val c = Theme.colors
    Box(modifier.aspectRatio(400f / 520f).semantics { if (description.isNotEmpty()) contentDescription = description }) {
        Box(
            Modifier.matchParentSize().graphicsLayer {
                val p = drop.value
                val land = (1f - abs(p - 0.7f) / 0.3f).coerceAtLeast(0f)
                val t = ((p - 0.7f) / 0.3f).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0.5f, 0.94f)
                scaleX = 1f + Motion.SQUASH * land / 2f; scaleY = 1f - Motion.SQUASH * land
                rotationZ = if (p < 0.7f) 0f else Motion.WOBBLE_DEGREES * sin(t * 2f * PI.toFloat()) * (1f - t)
            },
        ) {
            listOf(Fills[jarStage(memories)], look.ribbon.picture, look.charm.picture).forEach { Image(painterResource(it), null, Modifier.matchParentSize()) }
        }
        if (memories > settled && !motion.reduce) Canvas(Modifier.matchParentSize()) {
            // Falls towards the neck and is gone inside by the time the jar feels it.
            val p = (drop.value / 0.7f).coerceIn(0f, 1f)
            val w = size.width * 0.2f * (1f - 0.35f * p); val h = w * 0.7f
            withTransform({ translate(size.width / 2, size.height * (-0.28f + 0.5f * p * p)); rotate(-14f + 18f * p, Offset.Zero) }) {
                val a = if (p > 0.75f) (1f - p) / 0.25f else 1f
                drawRoundRect(c.paper, Offset(-w / 2, -h / 2), Size(w, h), CornerRadius(w * 0.08f), alpha = a)
                drawRoundRect(c.clay, Offset(-w / 2, -h / 2), Size(w, h), CornerRadius(w * 0.08f), Stroke(1.5.dp.toPx()), alpha = a)
                drawLine(c.clay, Offset(-w / 2, -h / 2), Offset(0f, h * 0.08f), 1.5.dp.toPx(), alpha = a)
                drawLine(c.clay, Offset(w / 2, -h / 2), Offset(0f, h * 0.08f), 1.5.dp.toPx(), alpha = a)
            }
        }
    }
}
