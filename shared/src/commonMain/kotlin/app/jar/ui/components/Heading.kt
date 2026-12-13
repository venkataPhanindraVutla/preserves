package app.jar.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import app.jar.ui.theme.Jar

/** A display heading with one serif accent word: "Something *beautiful*". */
@Composable
fun AccentHeading(prefix: String, accent: String, modifier: Modifier = Modifier) {
    val type = Jar.type
    Text(
        buildAnnotatedString {
            append(prefix)
            withStyle(SpanStyle(fontFamily = type.accent.fontFamily, fontStyle = type.accent.fontStyle, fontSize = type.accent.fontSize)) { append(accent) }
        },
        style = type.display,
        modifier = modifier.semantics { heading() },
    )
}
