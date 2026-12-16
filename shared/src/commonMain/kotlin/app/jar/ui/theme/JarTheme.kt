package app.jar.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import jar.shared.generated.resources.Caveat_Variable
import jar.shared.generated.resources.InstrumentSerif_Italic
import jar.shared.generated.resources.InstrumentSerif_Regular
import jar.shared.generated.resources.Jost_Variable
import jar.shared.generated.resources.Res
import org.jetbrains.compose.resources.Font

/** Tokens from docs/design/THEME.md. [accent] is the terracotta of buttons and links and passes contrast on text; [clay], [gold], [sage] and [rose] are for shapes only. */
@Immutable
data class JarColors(
    /** The page, painted top to bottom; [ground] is its middle, for sheets and anything that needs one colour. */
    val page: List<Color>,
    val ground: Color,
    val paper: Color,
    val ink: Color,
    val inkMuted: Color,
    val accent: Color,
    val onAccent: Color,
    /** Leave and delete. */
    val danger: Color,
    val clay: Color,
    val gold: Color,
    val sage: Color,
    val rose: Color,
    val dark: Boolean,
) {
    val line get() = ink.copy(alpha = if (dark) 0.22f else 0.14f)
}

val LightColors = JarColors(
    page = listOf(Color(0xFFFBE2CC), Color(0xFFFEF1E3), Color(0xFFFBE4D0)), ground = Color(0xFFFDEDDD), paper = Color(0xFFFFF8EA),
    ink = Color(0xFF43281F), inkMuted = Color(0xFF7A5545), accent = Color(0xFFA44C2D), onAccent = Color(0xFFFFF8EF), danger = Color(0xFF9C2F1F),
    clay = Color(0xFFC77F60), gold = Color(0xFFEBC06A), sage = Color(0xFFA8B99A), rose = Color(0xFFD9A6A2), dark = false,
)

/** Evening: a lamp-lit reading room, not a black screen. */
val DarkColors = JarColors(
    page = listOf(Color(0xFF341A14), Color(0xFF4A251B), Color(0xFF6B3726)), ground = Color(0xFF41211A), paper = Color(0xFF5A3428),
    ink = Color(0xFFFFEFE2), inkMuted = Color(0xFFE9CDBB), accent = Color(0xFFF6C6A4), onAccent = Color(0xFF43200F), danger = Color(0xFFFFC2AE),
    clay = Color(0xFFC77F60), gold = Color(0xFFEBC06A), sage = Color(0xFFA8B99A), rose = Color(0xFFD9A6A2), dark = true,
)

@Immutable
data class JarType(
    val display: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val small: TextStyle,
    /** The welcome screen's line. */
    val hero: TextStyle,
    val number: TextStyle,
    /** The one slanted word in a heading. */
    val accent: TextStyle,
    /** Handwriting, only for what people write and for prompts. */
    val note: TextStyle,
)

/** Fixed sizes: touch target 48, primary button 52, screen padding 24 (20 on the list screens), radii pane 24 / card 26 / row 18. */
object JarDims {
    val touch = 48.dp
    /** Drawn heights; a chip and a round button sit in a [touch] target. */
    val button = 52.dp
    val chip = 34.dp
    val round = 44.dp
    val screenPad = 24.dp
    val listPad = 20.dp
    val pane = 24.dp
    val card = 26.dp
    val gap = 16.dp
    val panePad = 16.dp
    val tight = 8.dp
    val screenTop = 40.dp
    val heroJar = 220.dp
}

private val LocalColors = compositionLocalOf { LightColors }
private val LocalType = compositionLocalOf<JarType> { error("JarTheme missing") }

object Jar {
    val colors: JarColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: JarType @Composable @ReadOnlyComposable get() = LocalType.current
}

@Composable
private fun jarType(ink: Color): JarType {
    // Jost and Caveat are variable fonts: one file per family, a weight axis per style.
    @Composable fun jost(w: Int) = Font(Res.font.Jost_Variable, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    val jost = FontFamily(jost(400), jost(500), jost(600))
    val serif = FontFamily(Font(Res.font.InstrumentSerif_Regular, FontWeight.Normal), Font(Res.font.InstrumentSerif_Italic, FontWeight.Normal, FontStyle.Italic))
    val caveat = FontFamily(Font(Res.font.Caveat_Variable, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))))
    return remember(ink, jost, serif, caveat) {
        val display = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 38.sp, lineHeight = 41.sp, letterSpacing = (-0.01).em, color = ink)
        JarType(
            display = display,
            title = TextStyle(fontFamily = jost, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp, color = ink),
            body = TextStyle(fontFamily = jost, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp, color = ink),
            small = TextStyle(fontFamily = jost, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp, color = ink),
            hero = display.copy(fontSize = 44.sp, lineHeight = 46.sp),
            number = TextStyle(fontFamily = jost, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, fontFeatureSettings = "tnum", color = ink),
            accent = display.copy(fontStyle = FontStyle.Italic),
            note = TextStyle(fontFamily = caveat, fontWeight = FontWeight.Medium, fontSize = 25.sp, lineHeight = 34.sp, color = ink),
        )
    }
}

@Composable
fun JarTheme(
    dark: Boolean = isSystemInDarkTheme(),
    motion: Motion = rememberMotion(),
    content: @Composable () -> Unit,
) {
    val colors = if (dark) DarkColors else LightColors
    val material = if (dark) darkColorScheme(background = colors.ground, surface = colors.paper, onBackground = colors.ink, onSurface = colors.ink, primary = colors.accent, onPrimary = colors.onAccent)
    else lightColorScheme(background = colors.ground, surface = colors.paper, onBackground = colors.ink, onSurface = colors.ink, primary = colors.accent, onPrimary = colors.onAccent)
    CompositionLocalProvider(LocalColors provides colors, LocalType provides jarType(colors.ink), LocalMotion provides motion) {
        MaterialTheme(colorScheme = material, content = content)
    }
}
