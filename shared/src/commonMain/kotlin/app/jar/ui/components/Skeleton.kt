package app.jar.ui.components

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.LocalMotion
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.retry
import org.jetbrains.compose.resources.stringResource

/** A placeholder block that breathes while something loads, and stays still when the system removes animations. Give it a size. */
@Composable
fun Modifier.skeleton(shape: Shape = RoundedCornerShape(8.dp)): Modifier {
    val breath = if (LocalMotion.current.reduce) null
    else rememberInfiniteTransition().animateFloat(0.45f, 1f, infiniteRepeatable(tween(700, easing = EaseInOut), RepeatMode.Reverse))
    // Read while drawing, so breathing never recomposes the screen.
    return graphicsLayer { alpha = breath?.value ?: 1f }.background(Jar.colors.ink.copy(alpha = 0.13f), shape)
}

/** Around a group of placeholders: a screen reader hears [label] once and none of the blocks. */
fun Modifier.loading(label: String): Modifier = clearAndSetSemantics { contentDescription = label; liveRegion = LiveRegionMode.Polite }

/** What did not work, or what just changed: a screen reader says it once it has finished what it was saying. */
@Composable
fun Said(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Jar.type.body)

/** In the place of content that could not be loaded: why, and "Try again". */
@Composable
fun LoadFailed(why: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(why, style = Jar.type.body)
        ActionChip(stringResource(Res.string.retry), onRetry)
    }
}
