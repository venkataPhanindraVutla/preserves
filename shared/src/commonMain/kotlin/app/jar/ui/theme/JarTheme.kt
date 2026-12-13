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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.jar.note.JarKind
import jar.shared.generated.resources.Caveat_Variable
import jar.shared.generated.resources.InstrumentSerif_Italic
import jar.shared.generated.resources.Jost_Variable
import jar.shared.generated.resources.Res
import org.jetbrains.compose.resources.Font

/** Tokens from docs/design/THEME.md. Teal is for shapes and icons only; [tealText] is the one that passes contrast on text. */
@Immutable
data class JarColors(
    val ground: Color,
    val paper: Color,
    val ink: Color,
    val inkMuted: Color,
    val teal: Color,
    val tealText: Color,
    val mustard: Color,
    val terracotta: Color,
    val olive: Color,
    val glassEdge: Color,
    val glassFillHigh: Color,
    val glassFillLow: Color,
    val dark: Boolean,
)

val LightColors = JarColors(
    ground = Color(0xFFF1E8D6), paper = Color(0xFFFFF8EC), ink = Color(0xFF2B2420), inkMuted = Color(0xFF5E5249),
    teal = Color(0xFF2F7F7A), tealText = Color(0xFF1F5C58), mustard = Color(0xFFE3A83B), terracotta = Color(0xFFD9643A), olive = Color(0xFF8A8F4A),
    glassEdge = Color.White.copy(alpha = 0.75f), glassFillHigh = Color.White.copy(alpha = 0.66f), glassFillLow = Color.White.copy(alpha = 0.20f),
    dark = false,
)

val DarkColors = JarColors(
    ground = Color(0xFF1E1915), paper = Color(0xFF2A231E), ink = Color(0xFFF3EAD8), inkMuted = Color(0xFFBFB2A0),
    teal = Color(0xFF4FA39D), tealText = Color(0xFF4FA39D), mustard = Color(0xFFE8B451), terracotta = Color(0xFFE07A52), olive = Color(0xFFA3A862),
    glassEdge = Color(0xFFF3EAD8).copy(alpha = 0.22f), glassFillHigh = Color(0xFF2A231E).copy(alpha = 0.66f), glassFillLow = Color(0xFF2A231E).copy(alpha = 0.20f),
    dark = true,
)

@Immutable
data class KindPalette(val color: Color)

private val KindColors = mapOf(
    JarKind.Beauty to Color(0xFFD9643A), JarKind.Worries to Color(0xFF4F6D8A), JarKind.Firsts to Color(0xFF8C5A3C),
    JarKind.Lessons to Color(0xFF8A8F4A), JarKind.Letters to Color(0xFFD98C8C), JarKind.Songs to Color(0xFF2F7F7A),
    JarKind.Places to Color(0xFF9DB39A), JarKind.OutOfContext to Color(0xFFE3A83B),
)

fun JarKind.palette() = KindPalette(KindColors.getValue(this))

@Immutable
data class JarType(
    val display: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val small: TextStyle,
    /** The app name on the welcome screen. */
    val hero: TextStyle,
    /** The serif line under it. */
    val lead: TextStyle,
    val label: TextStyle,
    val number: TextStyle,
    /** The one serif accent word in a heading. */
    val accent: TextStyle,
    /** Handwriting, only for note text on paper. */
    val note: TextStyle,
)

/** Fixed sizes: touch target 48, primary button 58, screen padding 24, radii pane 24 / card 26. */
object JarDims {
    val touch = 48.dp
    val button = 58.dp
    val screenPad = 24.dp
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
    val serif = FontFamily(Font(Res.font.InstrumentSerif_Italic, FontWeight.Normal, FontStyle.Italic))
    val caveat = FontFamily(Font(Res.font.Caveat_Variable, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))))
    return remember(ink, jost, serif, caveat) {
        JarType(
            display = TextStyle(fontFamily = jost, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 36.sp, letterSpacing = (-0.01).em, color = ink),
            title = TextStyle(fontFamily = jost, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp, color = ink),
            body = TextStyle(fontFamily = jost, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp, color = ink),
            small = TextStyle(fontFamily = jost, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp, color = ink),
            hero = TextStyle(fontFamily = jost, fontWeight = FontWeight.Medium, fontSize = 44.sp, lineHeight = 44.sp, letterSpacing = (-0.02).em, color = ink),
            lead = TextStyle(fontFamily = serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal, fontSize = 24.sp, lineHeight = 29.sp, color = ink),
            label = TextStyle(fontFamily = jost, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.22.em, color = ink),
            number = TextStyle(fontFamily = jost, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, fontFeatureSettings = "tnum", color = ink),
            accent = TextStyle(fontFamily = serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal, fontSize = 40.sp, lineHeight = 36.sp, color = ink),
            note = TextStyle(fontFamily = caveat, fontWeight = FontWeight.Medium, fontSize = 25.sp, lineHeight = 32.sp, color = ink),
        )
    }
}

@Composable
fun JarTheme(
    dark: Boolean = isSystemInDarkTheme(),
    motion: Motion = rememberMotion(),
    glass: GlassMode = rememberGlassMode(),
    content: @Composable () -> Unit,
) {
    val colors = if (dark) DarkColors else LightColors
    val material = if (dark) darkColorScheme(background = colors.ground, surface = colors.paper, onBackground = colors.ink, onSurface = colors.ink, primary = colors.ink, onPrimary = colors.paper)
    else lightColorScheme(background = colors.ground, surface = colors.paper, onBackground = colors.ink, onSurface = colors.ink, primary = colors.ink, onPrimary = colors.paper)
    CompositionLocalProvider(LocalColors provides colors, LocalType provides jarType(colors.ink), LocalMotion provides motion, LocalGlassMode provides glass) {
        MaterialTheme(colorScheme = material, content = content)
    }
}
