package app.jar.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect

/** Blur needs API 31+ (RenderEffect). Below that, or with reduce-transparency on, panes are solid paper. */
enum class GlassMode { Blur, Solid }

expect fun blurSupported(): Boolean

@Composable
fun rememberGlassMode(): GlassMode = remember { if (blurSupported()) GlassMode.Blur else GlassMode.Solid }

val LocalGlassMode = compositionLocalOf { GlassMode.Solid }

/** Set by Backdrop: the layer the panes blur. Null outside one, so a pane there is solid. */
val LocalHazeState = compositionLocalOf<HazeState?> { null }

val PaneShape = RoundedCornerShape(JarDims.pane)
val CardShape = RoundedCornerShape(JarDims.card)
val PillShape = RoundedCornerShape(percent = 50)
val RowShape = RoundedCornerShape(18.dp)

/** A plain paper card with a hairline edge, for rows that only hold text and a button. */
@Composable
fun Modifier.paperCard(shape: Shape = RowShape): Modifier =
    clip(shape).background(Jar.colors.paper, shape).border(1.dp, Jar.colors.ink.copy(alpha = 0.14f), shape)

/** The glass recipe: 135 degree white 66% to 20% fill, 1 dp edge plus a top highlight, shadow 0/14/34 ink 13%, blur 26. */
@Composable
fun Modifier.glass(shape: Shape = PaneShape, lift: Boolean = true): Modifier {
    val c = Jar.colors
    val haze = LocalHazeState.current
    val blur = LocalGlassMode.current == GlassMode.Blur && haze != null
    val shadowColor = c.ink.copy(alpha = 0.13f)
    val base = (if (lift) shadow(elevation = 14.dp, shape = shape, ambientColor = shadowColor, spotColor = shadowColor) else this).clip(shape)
    val fill = if (blur) {
        base.hazeEffect(haze) { style = HazeStyle(backgroundColor = c.ground, tint = null, blurRadius = 26.dp, noiseFactor = 0f) }
            .background(Brush.linearGradient(listOf(c.glassFillHigh, c.glassFillLow), start = Offset.Zero, end = Offset.Infinite), shape)
    } else base.background(c.paper, shape)
    return fill.border(1.dp, c.glassEdge, shape).drawWithContent {
        drawContent()
        val inset = minOf(size.height / 2, 12.dp.toPx())
        drawLine(Color.White.copy(alpha = if (c.dark) 0.10f else 0.95f), Offset(inset, 0.5f), Offset(size.width - inset, 0.5f), strokeWidth = 1.dp.toPx())
    }
}
