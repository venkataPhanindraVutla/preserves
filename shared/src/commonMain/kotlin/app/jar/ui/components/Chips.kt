package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.jar.note.JarKind
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.palette
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.join_header
import org.jetbrains.compose.resources.stringResource

/** A caps label above a group. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), style = Jar.type.label, modifier = modifier.semantics { heading() })

/** "AN INVITE", in the middle on one line. Larger text reaches further to the sides, so it starts lower, where the corner's sun is narrower. */
@Composable
fun InviteLabel() =
    SectionLabel(stringResource(Res.string.join_header), Modifier.padding(top = 36.dp * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)))

/** A small plain heading above a list or a field. */
@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = Jar.type.small.copy(color = Jar.colors.inkMuted, fontWeight = FontWeight.SemiBold))

/** The drawn pill: 34 dp tall, growing with the text. Its callers put it in a 48 dp touch target. */
@Composable
private fun ChipFace(text: String, filled: Boolean, color: Color, icon: (@Composable (Color) -> Unit)?) {
    val c = Jar.colors
    val ink = if (filled) c.paper else color
    Row(
        // The outer padding only shows when large text makes the pill as tall as its target: it keeps two rows of pills apart.
        Modifier.padding(vertical = 3.dp).defaultMinSize(minHeight = JarDims.chip).let { if (filled) it.background(c.ink, PillShape) else it.border(1.dp, c.ink.copy(alpha = 0.24f), PillShape) }
            .padding(horizontal = 13.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        icon?.invoke(ink)
        Text(text, style = Jar.type.small.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = ink))
    }
}

/** A pill the user can pick: ink when on, outlined when off. */
@Composable
fun ChoiceChip(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.defaultMinSize(minHeight = JarDims.touch, minWidth = JarDims.touch).clip(PillShape).selectable(on, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { ChipFace(text, on, Jar.colors.ink, null) }
}

/** A pill that does something: outlined, or [filled] when it is what the row is for. [color] is for a warning like Leave; not [enabled] while something runs. */
@Composable
fun ActionChip(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false,
    description: String? = null, color: Color = Jar.colors.ink, enabled: Boolean = true, icon: (@Composable (Color) -> Unit)? = null,
) {
    Box(
        modifier.defaultMinSize(minHeight = JarDims.touch, minWidth = JarDims.touch).clip(PillShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .let { if (description != null) it.semantics { contentDescription = description } else it },
        contentAlignment = Alignment.Center,
    ) { ChipFace(text, filled, if (enabled) color else Jar.colors.inkMuted, icon) }
}

/** The round "+": 44 dp drawn in a 48 dp target. [filled] when the note is still to be added. */
@Composable
fun PlusButton(description: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = true) {
    val c = Jar.colors
    Box(
        modifier.size(JarDims.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(JarDims.round).let { if (filled) it.background(c.ink, CircleShape) else it.border(1.dp, c.ink.copy(alpha = 0.28f), CircleShape) },
            contentAlignment = Alignment.Center,
        ) { PathIcon(ICON_PLUS, if (filled) c.paper else c.ink, 18.dp, 2.2f) }
    }
}

/** A person's initial on a coloured circle; [index] is their place in the list and picks the colour. Decorative: the name is beside it. */
@Composable
fun PersonDot(name: String, index: Int, modifier: Modifier = Modifier, size: Dp = 32.dp) {
    val c = Jar.colors
    val fill = listOf(c.teal, c.terracotta, c.mustard, JarKind.Letters.palette().color, c.olive)[index % 5]
    // On the light theme's teal only paper is readable; every other fill takes the dark colour.
    val ink = if (c.dark) c.ground else if (fill == c.teal) c.paper else c.ink
    Box(modifier.size(size).background(fill, CircleShape).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        // Sized by the circle, not the phone's text size, so it never spills out.
        Text(name.take(1).uppercase(), style = Jar.type.small.copy(fontSize = (size.value * 0.42f / LocalDensity.current.fontScale).sp, fontWeight = FontWeight.SemiBold, color = ink))
    }
}
