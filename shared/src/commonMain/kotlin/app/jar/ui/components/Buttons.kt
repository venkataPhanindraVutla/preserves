package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.glass

/**
 * The one primary action on a screen: ink pill, paper text, full width, 52 dp and taller when large text wraps. [dim] is how it
 * looks when it cannot be used: solid, so nothing behind it shows, and still readable. One that is dim but enabled says what is missing.
 */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, dim: Boolean = !enabled, icon: (@Composable (Color) -> Unit)? = null) {
    val c = Jar.colors
    val ink = if (dim) c.inkMuted else c.paper
    Row(
        modifier.fillMaxWidth().heightIn(min = JarDims.button).clip(PillShape).background(if (dim) c.ink.copy(alpha = 0.14f).compositeOver(c.ground) else c.ink)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.invoke(ink)
        ButtonText(text, ink, FontWeight.SemiBold)
    }
}

/** A secondary action: a glass pill, same height. */
@Composable
fun GlassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().heightIn(min = JarDims.button).glass(PillShape, lift = false)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) { ButtonText(text, if (enabled) Jar.colors.ink else Jar.colors.inkMuted, FontWeight.Medium) }
}

@Composable
private fun RowScope.ButtonText(text: String, color: Color, weight: FontWeight) =
    Text(text, Modifier.weight(1f, fill = false), style = Jar.type.body.copy(fontSize = 16.sp, fontWeight = weight, color = color, textAlign = TextAlign.Center))

/** A quiet text action. Keeps a 48 dp touch target. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, muted: Boolean = false) {
    Row(
        modifier.defaultMinSize(minHeight = JarDims.touch, minWidth = JarDims.touch)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(text, style = Jar.type.body.copy(color = if (muted || !enabled) Jar.colors.inkMuted else Jar.colors.tealText, textDecoration = if (enabled) TextDecoration.Underline else null))
    }
}
