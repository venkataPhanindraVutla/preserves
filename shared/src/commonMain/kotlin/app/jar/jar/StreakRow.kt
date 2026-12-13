package app.jar.jar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Who has dropped this week: a filled avatar with a tick, or a hollow dashed ring, then "3 of 5 this week". Words back up the marks. */
@Composable
fun StreakRow(streaks: List<Streak>, modifier: Modifier = Modifier) {
    val c = Theme.colors
    val fills = listOf(c.teal, c.mustard, c.terracotta, c.olive)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(JarDims.tight)) {
            streaks.forEachIndexed { i, s ->
                val said = stringResource(if (s.droppedThisWeek) Res.string.streak_done else Res.string.streak_waiting, s.displayName)
                val ring = c.inkMuted
                Box(
                    Modifier.size(JarDims.avatar).clearAndSetSemantics { contentDescription = said }
                        .let {
                            if (s.droppedThisWeek) it.background(fills[i % fills.size], CircleShape)
                            else it.drawBehind { drawCircle(ring, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(s.avatar, style = Theme.type.small)
                    if (s.droppedThisWeek) Text("✓", Modifier.align(Alignment.BottomEnd).background(c.paper, CircleShape), style = Theme.type.label.copy(color = c.tealText, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified))
                }
            }
        }
        Text(stringResource(Res.string.streak_summary, streaks.count { it.droppedThisWeek }, streaks.size), style = Theme.type.small.copy(color = c.inkMuted))
    }
}
