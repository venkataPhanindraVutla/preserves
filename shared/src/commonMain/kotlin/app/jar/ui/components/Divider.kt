package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar

/** A hairline between two rows of a card. */
@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Jar.colors.line))
