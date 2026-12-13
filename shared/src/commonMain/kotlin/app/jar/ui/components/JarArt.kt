package app.jar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import app.jar.ui.theme.Jar

private const val BODY = "M52 74C52 86 28 90 28 110L28 240C28 258 60 266 110 266C160 266 192 258 192 240L192 110C192 90 168 86 168 74Z"
private val Brass = listOf(Color(0xFF7A6848), Color(0xFFE8DAB6), Color(0xFFA8915F), Color(0xFFF4E9CB), Color(0xFF9C8656), Color(0xFF6E5D40))
private val NoteFills = listOf(Color(0xFFF4ECDB), Color(0xFFE9BE6A), Color(0xFFE6A282), Color(0xFF9CC6BF))

/**
 * A compact jar: glass body, ribbed brass lid, twine and a tag, with [level] (0..1) of folded notes inside.
 * The full 27-slot RealJar port comes with the jar screens; this is enough for sign-in and empty states.
 * [description] is the accessibility label.
 */
@Composable
fun JarArt(level: Float, tag: String, description: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val ink = Jar.colors.ink
    val tagStyle = Jar.type.label
    Canvas(modifier.aspectRatio(220f / 290f).semantics { contentDescription = description }) {
        scale(size.width / 220f, pivot = Offset.Zero) {
            val body = PathParser().parsePathString(BODY).toPath()
            drawOval(Brush.radialGradient(listOf(ink.copy(alpha = .32f), Color.Transparent), Offset(110f, 272f), 92f), Offset(18f, 261f), Size(184f, 22f))
            drawPath(body, Brush.horizontalGradient(listOf(Color(0xFF7E9C97).copy(.32f), Color(0xFFE6F0EC).copy(.18f), Color(0xFFE6F0EC).copy(.18f), Color(0xFF7E9C97).copy(.38f)), 28f, 192f))
            clipPath(body) {
                val count = (level.coerceIn(0f, 1f) * 12).toInt()
                repeat(count) { i ->
                    val row = i / 3; val col = i % 3
                    rotate((i * 37 % 21 - 10).toFloat(), Offset(60f + col * 50f, 238f - row * 17f)) {
                        drawRoundRect(NoteFills[i % NoteFills.size], Offset(38f + col * 50f, 225f - row * 17f), Size(44f, 26f), CornerRadius(1.5f))
                    }
                }
            }
            drawPath(body, Brush.horizontalGradient(listOf(Color(0xFF5E7C77).copy(.34f), Color(0xFF5E7C77).copy(.06f), Color(0xFF5E7C77).copy(.06f), Color(0xFF5E7C77).copy(.4f)), 28f, 192f))
            drawPath(body, Color(0xFF4E6763).copy(.45f), style = Stroke(1.4f))
            drawRoundRect(Color.White.copy(.62f), Offset(38f, 104f), Size(7f, 138f), CornerRadius(3.5f))
            // Lid: a brass band with a top ellipse, then twine and the tag.
            drawRect(Brush.horizontalGradient(Brass, 48f, 172f), Offset(48f, 34f), Size(124f, 22f))
            drawOval(Color(0xFFD9C9A0), Offset(48f, 25f), Size(124f, 18f))
            drawOval(Color(0xFF8F7B52).copy(.5f), Offset(60f, 28f), Size(100f, 12f), style = Stroke(1f))
            drawPath(PathParser().parsePathString("M50 78Q110 90 170 78").toPath(), Color(0xFF9A7A50), style = Stroke(3f))
            rotate(9f, Offset(146f, 97f)) {
                drawRoundRect(Color(0xFFF7F0E0), Offset(146f, 97f), Size(52f, 30f), CornerRadius(3f))
                drawRoundRect(Color(0xFFC9B996), Offset(146f, 97f), Size(52f, 30f), CornerRadius(3f), style = Stroke(1f))
                drawText(measurer, tag, Offset(158f, 105f), tagStyle.copy(fontSize = (9f / density).sp, letterSpacing = 0.sp, color = ink))
            }
        }
    }
}
