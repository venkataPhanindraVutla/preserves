package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.LocalHazeState

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** A panel at the bottom of the screen, as tall as its content; it scrolls when large text or the keyboard leaves no room. A tap above it closes it. */
@Composable
fun BoxScope.BottomSheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = Jar.colors
    Box(Modifier.matchParentSize().background(if (c.dark) Color.Black.copy(alpha = 0.55f) else c.ink.copy(alpha = 0.38f)).pointerInput(Unit) { detectTapGestures { onClose() } })
    // Solid ground: no blur shows through.
    CompositionLocalProvider(LocalHazeState provides null) {
        Column(
            Modifier.align(Alignment.BottomCenter).statusBarsPadding().padding(top = JarDims.gap).fillMaxWidth().clip(SheetShape).background(c.ground)
                .pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = JarDims.listPad, vertical = JarDims.gap),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}
