package app.jar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.LightColors
import app.jar.ui.theme.lifted

/** A photo print: white border, wider at the foot, where [caption] is written. It is paper, so it is light in the evening too. */
@Composable
fun Print(modifier: Modifier = Modifier, caption: String? = null, photo: @Composable () -> Unit) {
    val shape = RoundedCornerShape(3.dp)
    Column(modifier.lifted(shape).background(Color(0xFFFFFDF8), shape).padding(start = 9.dp, top = 9.dp, end = 9.dp, bottom = if (caption == null) 24.dp else 6.dp)) {
        photo()
        if (caption != null) Text(caption, Modifier.padding(top = 6.dp), style = Jar.type.note.copy(fontSize = 20.sp, lineHeight = 24.sp, color = LightColors.inkMuted))
    }
}
