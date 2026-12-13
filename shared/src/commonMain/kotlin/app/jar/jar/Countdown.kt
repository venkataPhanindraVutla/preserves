package app.jar.jar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.PillShape
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration

/** "3 days", "5 h" or "12 min": the largest whole unit, never below a minute. */
@Composable
fun Duration.short(): String = when {
    inWholeDays > 1 -> stringResource(Res.string.count_days, inWholeDays.toInt())
    inWholeDays == 1L -> stringResource(Res.string.count_day_one)
    inWholeHours > 0 -> stringResource(Res.string.count_hours, inWholeHours.toInt())
    else -> stringResource(Res.string.count_min, inWholeMinutes.toInt().coerceAtLeast(1))
}

/** The mustard pill: time to the first day notes are accepted, then to the next opening. */
@Composable
fun Countdown(state: JarState, modifier: Modifier = Modifier) {
    val left = state.countdown.short()
    Text(
        stringResource(if (state.notStarted) Res.string.countdown_start else Res.string.countdown_opens, left),
        modifier.background(Theme.colors.mustard, PillShape).padding(horizontal = JarDims.gap, vertical = JarDims.tight),
        style = Theme.type.small.copy(color = Theme.colors.ink),
    )
}
