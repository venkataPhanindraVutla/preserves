package app.jar.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import app.jar.ui.theme.Jar

/** A display heading with one serif accent word: "Something *beautiful*". */
@Composable
fun AccentHeading(prefix: String, accent: String, modifier: Modifier = Modifier, size: TextUnit = Jar.type.display.fontSize) {
    val type = Jar.type
    Text(
        buildAnnotatedString {
            append(prefix)
            withStyle(SpanStyle(fontFamily = type.accent.fontFamily, fontStyle = type.accent.fontStyle, fontSize = type.accent.fontSize * (size.value / type.display.fontSize.value))) { append(accent) }
        },
        style = if (size == type.display.fontSize) type.display else type.display.copy(fontSize = size, lineHeight = size * 1.1f),
        modifier = modifier.semantics { heading() },
    )
}
