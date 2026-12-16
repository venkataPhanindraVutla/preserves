package app.jar.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import app.jar.ui.theme.Jar
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.join_header
import org.jetbrains.compose.resources.stringResource

/** A serif heading with one slanted word: "Your little *world*". [after] follows it. */
@Composable
fun AccentHeading(prefix: String, accent: String, modifier: Modifier = Modifier, after: String = "", size: TextUnit = Jar.type.display.fontSize, align: TextAlign = TextAlign.Start) {
    val type = Jar.type
    Text(
        buildAnnotatedString {
            append(prefix)
            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(accent) }
            append(after)
        },
        style = type.display.copy(fontSize = size, lineHeight = size * 1.08f, textAlign = align),
        modifier = modifier.semantics { heading() },
    )
}

/** "An invite", over both invite screens. */
@Composable
fun InviteLabel() = Text(stringResource(Res.string.join_header), Modifier.fillMaxWidth(), style = Jar.type.body.copy(color = Jar.colors.inkMuted, textAlign = TextAlign.Center))
