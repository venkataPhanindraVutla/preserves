package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import app.jar.note.JarKind
import app.jar.ui.theme.Jar
import app.jar.ui.theme.palette

/** A note on paper, in handwriting. [kind] adds a coloured strip along the top edge. */
@Composable
fun PaperNote(text: String, modifier: Modifier = Modifier, kind: JarKind? = null, tilt: Float = 0f) {
    val shape = RoundedCornerShape(4.dp)
    Column(
        modifier.rotate(tilt).shadow(4.dp, shape, ambientColor = Jar.colors.ink.copy(alpha = 0.2f), spotColor = Jar.colors.ink.copy(alpha = 0.2f))
            .background(Jar.colors.paper, shape),
    ) {
        if (kind != null) Box(Modifier.fillMaxWidth().background(kind.palette().color, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).padding(vertical = 3.dp))
        Text(text, style = Jar.type.note, modifier = Modifier.padding(16.dp))
    }
}
