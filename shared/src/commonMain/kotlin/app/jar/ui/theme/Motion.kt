package app.jar.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember

/** True when the system animator scale is 0 (Android) or Reduce Motion is on (iOS). */
@Composable
expect fun systemReduceMotion(): Boolean

/**
 * Motion per THEME.md. With [reduce] on, every spec snaps to its end state. Nothing is linear; UI moves finish within 300 ms,
 * except the seal, which is the one exaggerated move.
 */
class Motion(val reduce: Boolean) {
    private val slowInOut = CubicBezierEasing(0.3f, 0.75f, 0.3f, 1.0f)

    /** The note lifts [LIFT_DP] before it falls, squashes [SQUASH] on landing, then settles. */
    val noteDrop: FiniteAnimationSpec<Float> = if (reduce) snap() else tween(durationMillis = 300, easing = slowInOut)
    val jarFill: FiniteAnimationSpec<Float> = if (reduce) snap() else tween(durationMillis = 300, easing = slowInOut)
    /** A note unfolding onto the reader's paper. */
    val unfold: FiniteAnimationSpec<Float> = if (reduce) snap() else tween(durationMillis = 300, easing = slowInOut)
    val seal: FiniteAnimationSpec<Float> = if (reduce) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)

    companion object {
        const val LIFT_DP = 4f
        const val SQUASH = 0.06f
        const val WOBBLE_DEGREES = 2f
    }
}

val LocalMotion = compositionLocalOf { Motion(reduce = false) }

@Composable
fun rememberMotion(): Motion {
    val reduce = systemReduceMotion()
    return remember(reduce) { Motion(reduce) }
}
