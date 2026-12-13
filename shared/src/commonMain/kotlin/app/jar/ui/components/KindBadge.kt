package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.jar.note.JarKind
import app.jar.ui.label
import app.jar.ui.theme.Jar
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.glass
import app.jar.ui.theme.palette

/** The kind's colour as a dot, its name as ink text: colour is never the only signal. */
@Composable
fun KindBadge(kind: JarKind, modifier: Modifier = Modifier) {
    Row(
        modifier.glass(PillShape, lift = false).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(10.dp).background(kind.palette().color, CircleShape))
        Text(kind.label(), style = Jar.type.body)
    }
}
