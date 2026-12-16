package app.jar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.jar.ui.theme.JarDims
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val GOOGLE_PATHS = listOf(
    "M21.6 12.2c0-.7-.1-1.4-.2-2H12v3.8h5.4a4.6 4.6 0 0 1-2 3v2.5h3.2c1.9-1.7 3-4.3 3-7.3z" to 1f,
    "M12 22c2.7 0 5-.9 6.6-2.4l-3.2-2.5c-.9.6-2 1-3.4 1-2.6 0-4.8-1.8-5.6-4.1H3.1v2.6A10 10 0 0 0 12 22z" to .85f,
    "M6.4 14a6 6 0 0 1 0-3.9V7.5H3.1a10 10 0 0 0 0 9z" to .7f,
    "M12 6c1.5 0 2.8.5 3.8 1.5l2.9-2.9A10 10 0 0 0 3.1 7.5l3.3 2.6C7.2 7.8 9.4 6 12 6z" to .55f,
)

/** The Google G from the canvas, one colour at four strengths. Decorative: the button text names it. */
@Composable
fun GoogleMark(color: Color, size: Dp = 18.dp) {
    val paths = GOOGLE_PATHS.map { (d, a) -> PathParser().parsePathString(d).toPath() to a }
    Canvas(Modifier.size(size)) {
        scale(this.size.minDimension / 24f, pivot = Offset.Zero) { paths.forEach { (p, a) -> drawPath(p, color.copy(alpha = a)) } }
    }
}

/** An icon-only back chevron in a 48 dp target. */
@Composable
fun BackChevron(onClick: () -> Unit, description: String, color: Color) {
    Box(
        Modifier.size(JarDims.touch).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val p = Path().apply { moveTo(size.width * .65f, size.height * .1f); lineTo(size.width * .25f, size.height * .5f); lineTo(size.width * .65f, size.height * .9f) }
            drawPath(p, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

const val ICON_INVITE = "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8M19 8v6M22 11h-6"
const val ICON_GROUPS = "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8M22 21v-2a4 4 0 0 0-3-3.9M16 3.1a4 4 0 0 1 0 7.8"
const val ICON_RENAME = "M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z"
const val ICON_LEAVE = "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9"
const val ICON_DELETE = "M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6"
const val ICON_NEXT = "M9 6l6 6-6 6"
const val ICON_PLUS = "M12 5v14M5 12h14"

/** A stroked line icon from a 24 x 24 SVG path. Decorative: the text beside it names it. */
@Composable
fun PathIcon(path: String, color: Color, size: Dp = 20.dp, strokeWidth: Float = 2f) {
    val p = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.minDimension / 24f, pivot = Offset.Zero) { drawPath(p, color, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}
