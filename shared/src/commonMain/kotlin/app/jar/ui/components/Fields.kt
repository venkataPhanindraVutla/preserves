package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.jar.account.CODE_LENGTH
import app.jar.ui.text
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims

private val FieldShape = RoundedCornerShape(18.dp)

/** A paper field with a small label above it. [label] is also its accessibility name. */
@Composable
fun JarField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    textStyle: TextStyle = Jar.type.body,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val c = Jar.colors
    var focused by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = Jar.type.small.copy(color = c.inkMuted, fontWeight = FontWeight.SemiBold))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = textStyle,
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth().heightIn(min = JarDims.touch + 2.dp).onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = label; if (error != null) error(error) },
            decorationBox = { inner ->
                Box(
                    Modifier.background(c.paper, FieldShape).border(if (focused) 2.dp else 1.dp, if (error != null) c.danger else if (focused) c.accent else c.line, FieldShape).padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { inner() }
            },
        )
        if (error != null) Text(error, style = Jar.type.body.copy(color = c.ink))
    }
}

/** One box per code digit, driven by one hidden field, so paste and autofill fill them all. */
@Composable
fun CodeBoxes(value: String, onValueChange: (String) -> Unit, description: String, error: Boolean, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
    val c = Jar.colors
    BasicTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(CODE_LENGTH)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = description },
        decorationBox = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(CODE_LENGTH) { i ->
                    val active = i == value.length.coerceAtMost(CODE_LENGTH - 1)
                    Box(
                        Modifier.weight(1f).heightIn(min = JarDims.button).background(c.paper, FieldShape)
                            .border(if (active) 2.dp else 1.dp, if (error) c.danger else if (active) c.accent else c.line, FieldShape),
                        contentAlignment = Alignment.Center,
                    ) { Text(value.getOrNull(i)?.toString().orEmpty(), style = Jar.type.number, textAlign = TextAlign.Center) }
                }
            }
        },
    )
}
