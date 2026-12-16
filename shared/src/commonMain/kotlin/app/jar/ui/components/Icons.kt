package app.jar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims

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

/** Back, lined up with the page's edge. */
@Composable
fun BackChevron(onClick: () -> Unit, description: String) = IconTap(ICON_BACK, description, onClick, Modifier.offset(x = (-13).dp))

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

const val ICON_CLOSE = "M6 6l12 12M18 6L6 18"
const val ICON_BACK = "M15 5l-7 7 7 7"
const val ICON_DOWN = "M6 9l6 6 6-6"
const val ICON_SHUFFLE = "M3 7h4l10 10h4M3 17h4l3-3M14 10l3-3h4M18 4l3 3-3 3M18 14l3 3-3 3"
const val ICON_HOME = "M4 11l8-7 8 7v9h-5v-6H9v6H4z"
const val ICON_OPENED = "M8 9h8M7.500 9C5.500 11 5 13.500 5 15.500 5 18.500 6.800 20 9 20h6c2.200 0 4-1.500 4-4.500 0-2-.5-4.500-2.500-6.500M9 9V7.500h6V9M15.500 4.500l3.500-1.500M12 4V2M8.500 4.500L5 3"
const val ICON_ME = "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8M4.500 20c1-4 4-6 7.500-6s6.500 2 7.500 6"
const val ICON_PHOTO = "M4 7h3l2-2.500h6L17 7h3v12H4zM12 16.500a3.500 3.500 0 1 0 0-7 3.500 3.500 0 0 0 0 7"
const val ICON_MIC = "M12 15a3 3 0 0 0 3-3V6a3 3 0 0 0-6 0v6a3 3 0 0 0 3 3M5.500 11.500a6.500 6.500 0 0 0 13 0M12 18v3"
const val ICON_SONG = "M9 18V5.500l11-2V16M9 18a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0M20 16a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0"
const val ICON_PIN = "M12 21s7-6.200 7-11.500a7 7 0 0 0-14 0C5 14.800 12 21 12 21zM12 12a2.500 2.500 0 1 0 0-5 2.500 2.500 0 0 0 0 5"
const val ICON_PLAY = "M8 5v14l11-7z"
const val ICON_STOP = "M7 7h10v10H7z"
const val ICON_LOCK = "M6 11h12v9H6zM8.500 11V8a3.500 3.500 0 0 1 7 0v3"

/** An icon alone, in a 48 dp target. */
@Composable
fun IconTap(path: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, size: Dp = 22.dp) = Box(
    modifier.size(JarDims.touch).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
) { PathIcon(path, if (enabled) Jar.colors.ink else Jar.colors.inkMuted.copy(alpha = 0.5f), size) }
