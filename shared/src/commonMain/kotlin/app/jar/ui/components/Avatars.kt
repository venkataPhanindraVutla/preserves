package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.profile_avatar_description
import org.jetbrains.compose.resources.stringResource

/** Stored as the profile's avatar text. */
val Avatars = listOf("🫙", "🌻", "🦊", "🐙", "🌵", "🍋", "🪁", "🐢")

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AvatarPicker(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Jar.colors
    FlowRow(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Avatars.forEach { a ->
            val on = a == selected
            val description = stringResource(Res.string.profile_avatar_description, a)
            Box(
                Modifier.size(JarDims.touch).background(c.paper, CircleShape).border(if (on) 2.dp else 1.dp, if (on) c.ink else c.inkMuted.copy(alpha = 0.4f), CircleShape)
                    .selectable(on, role = Role.RadioButton, onClick = { onSelect(a) }).semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) { Text(a, style = Jar.type.title) }
        }
    }
}
