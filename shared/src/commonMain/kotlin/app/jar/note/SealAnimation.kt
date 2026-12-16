package app.jar.note

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.LocalMotion
import app.jar.ui.theme.Motion
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.sheet_sealed
import org.jetbrains.compose.resources.stringResource

/**
 * A wax seal stamped onto the sheet: it grows with the bouncy `seal` spring and wobbles as it settles, then calls [onDone].
 * With reduce motion the spring snaps, so it ends at once. Taps are swallowed while it plays.
 */
@Composable
fun SealAnimation(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, motion.seal)
        onDone()
    }
    val c = Jar.colors
    val sealed = stringResource(Res.string.sheet_sealed)
    Box(
        modifier.fillMaxSize().background(c.ground.copy(alpha = 0.7f * progress.value.coerceIn(0f, 1f))).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier.size(120.dp).semantics { contentDescription = sealed; liveRegion = LiveRegionMode.Polite }.graphicsLayer {
                val p = progress.value
                scaleX = p; scaleY = p
                rotationZ = (1f - p.coerceIn(0f, 1f)) * Motion.WOBBLE_DEGREES * 6f
            },
        ) {
            val r = size.minDimension / 2
            drawCircle(c.accent, r)
            drawCircle(c.onAccent, r * 0.68f, style = Stroke(3.dp.toPx()))
            drawCircle(c.onAccent, r * 0.12f)
        }
    }
}
