package app.jar.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val PaneShape = RoundedCornerShape(JarDims.pane)
val PillShape = RoundedCornerShape(percent = 50)
val RowShape = RoundedCornerShape(22.dp)

/** A paper card with a hairline edge. */
@Composable
fun Modifier.paperCard(shape: Shape = RowShape): Modifier =
    clip(shape).background(Jar.colors.paper, shape).border(1.dp, Jar.colors.line, shape)

/** A soft warm shadow, for what floats: the main button, the bar, a photo. */
@Composable
fun Modifier.lifted(shape: Shape, by: Dp = 8.dp): Modifier {
    val c = (if (Jar.colors.dark) Jar.colors.page.first() else Jar.colors.accent).copy(alpha = 0.45f)
    return shadow(by, shape, ambientColor = c, spotColor = c)
}
