package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.glass

/** A caps label above a group. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), style = Jar.type.label, modifier = modifier.semantics { heading() })

/** A pill the user can pick: ink when on, glass when off. 48 dp tall. */
@Composable
fun ChoiceChip(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, description: String? = null, icon: (@Composable () -> Unit)? = null) {
    val c = Jar.colors
    Row(
        modifier.defaultMinSize(minHeight = JarDims.touch).let { if (on) it.clip(PillShape).background(c.ink, PillShape) else it.glass(PillShape, lift = false) }
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .let { if (description != null) it.semantics { contentDescription = description } else it }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon?.invoke()
        Text(text, style = Jar.type.body.copy(color = if (on) c.paper else c.ink))
    }
}

/** A round friend initial in [fill]; ringed when picked. 48 dp. */
@Composable
fun FriendDot(initial: String, fill: androidx.compose.ui.graphics.Color, on: Boolean, onClick: () -> Unit, description: String) {
    val c = Jar.colors
    Box(
        Modifier.size(JarDims.touch).selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp).background(fill, androidx.compose.foundation.shape.CircleShape)
                .let { if (on) it.border(2.dp, c.ink, androidx.compose.foundation.shape.CircleShape) else it },
            contentAlignment = Alignment.Center,
        ) { Text(initial, style = Jar.type.body.copy(color = if (fill == c.mustard) c.ink else c.paper)) }
    }
}
