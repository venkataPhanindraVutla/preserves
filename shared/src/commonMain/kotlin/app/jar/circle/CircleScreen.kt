package app.jar.circle

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.jar.Jar
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CalmShapes
import app.jar.ui.components.ChoiceChip
import app.jar.ui.components.GlassButton
import app.jar.ui.components.PrimaryButton
import app.jar.ui.text
import androidx.compose.foundation.layout.wrapContentHeight
import kotlinx.datetime.LocalTime
import app.jar.ui.components.SectionLabel
import app.jar.ui.components.TextAction
import app.jar.ui.label
import app.jar.ui.who
import app.jar.ui.theme.CardShape
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.glass
import app.jar.ui.theme.palette
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun CircleScreen(
    circle: Circle,
    model: CircleModel,
    onShare: (String) -> Unit,
    onNewJar: (List<Jar>, List<Member>) -> Unit,
    onOpenJar: (String) -> Unit,
    onLeave: () -> Unit,
    onBack: () -> Unit,
    onCopy: (String) -> Unit = {},
    me: String = "",
    myName: String = "",
    now: kotlin.time.Instant = kotlin.time.Clock.System.now(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    CircleContent(circle, state, onShare, { onNewJar(state.jars, state.members) }, onOpenJar, onLeave, onBack, model::setReminder, onCopy, me, { model.remove(it.userId) }, myName, now)
}

@Composable
fun CircleContent(
    circle: Circle,
    state: CircleState,
    onShare: (String) -> Unit,
    onNewJar: () -> Unit,
    onOpenJar: (String) -> Unit,
    onLeave: () -> Unit,
    onBack: () -> Unit,
    onReminder: (Int, LocalTime) -> Unit = { _, _ -> },
    onCopy: (String) -> Unit = {},
    /** The signed-in user: the maker (circle.createdBy) sees a Remove button on everyone else. */
    me: String = "",
    onRemove: (Member) -> Unit = {},
    myName: String = "",
    now: kotlin.time.Instant = kotlin.time.Clock.System.now(),
) {
    var removing by remember { mutableStateOf<Member?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val shareText = app.jar.jar.circleShareText(circle, myName, now)
    Backdrop({ CalmShapes() }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BackChevron(onBack, stringResource(Res.string.back), Theme.colors.ink)
                Row(Modifier.weight(1f)) {}
                Row(
                    Modifier.defaultMinSize(minHeight = JarDims.touch).glass(PillShape, lift = false).clickable(role = Role.Button) { onShare(shareText) }.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text(stringResource(Res.string.circle_invite), style = Theme.type.body) }
            }
            val words = circle.name.trim().substringBeforeLast(' ', "")
            AccentHeading(if (words.isEmpty()) "" else "$words ", circle.name.trim().substringAfterLast(' '))
            Text(stringResource(Res.string.circle_members, state.members.size), style = Theme.type.body.copy(color = Theme.colors.inkMuted))
            val maker = me.isNotEmpty() && circle.createdBy == me
            state.members.forEach { m ->
                Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = JarDims.touch), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(m.avatar, style = Theme.type.title)
                    Text(m.displayName, Modifier.weight(1f), style = Theme.type.body)
                    if (maker && m.userId != me) {
                        val desc = stringResource(Res.string.circle_remove_desc, m.displayName)
                        TextAction(stringResource(Res.string.circle_remove), { removing = m }, Modifier.semantics { contentDescription = desc }, muted = true)
                    }
                }
            }
            removing?.let { m ->
                Column(Modifier.fillMaxWidth().glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                    Text(stringResource(Res.string.circle_remove_title, m.displayName, circle.name), style = Theme.type.title)
                    Text(stringResource(Res.string.circle_remove_body), style = Theme.type.body)
                    GlassButton(stringResource(Res.string.circle_remove_confirm), { onRemove(m); removing = null })
                    TextAction(stringResource(Res.string.circle_leave_keep), { removing = null })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                Text(stringResource(Res.string.duo_wait_code, circle.code), style = Theme.type.number)
                TextAction(stringResource(Res.string.circle_copy_code), { onCopy(circle.code) })
            }
            val (day, time) = state.reminder ?: (circle.reminderWeekday to circle.reminderTime)
            Text(
                stringResource(Res.string.circle_reminder, stringResource(weekday(day)), time.toString().take(5)),
                style = Theme.type.small.copy(color = Theme.colors.inkMuted),
                modifier = Modifier.defaultMinSize(minHeight = JarDims.touch).clickable(role = Role.Button) { picking = !picking }.wrapContentHeight(Alignment.CenterVertically),
            )
            if (picking) ReminderPicker(day, time, onSave = { d, t -> onReminder(d, t); picking = false }, onCancel = { picking = false })
            if (state.offline) Text(stringResource(Res.string.offline_last_seen), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
            state.error?.let { Text(it.text(), style = Theme.type.body) }

            SectionLabel(stringResource(Res.string.circle_jars))
            if (state.jars.isEmpty()) Text(stringResource(Res.string.circle_jars_empty), style = Theme.type.body.copy(color = Theme.colors.inkMuted))
            state.jars.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { j -> JarCard(j, Modifier.weight(1f)) { onOpenJar(j.id) } }
                    if (row.size == 1) Row(Modifier.weight(1f)) {}
                }
            }
            GlassButton(stringResource(Res.string.circle_new_jar), onNewJar)

            if (leaving) {
                Column(Modifier.fillMaxWidth().glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                    Text(stringResource(Res.string.circle_leave_title, circle.name), style = Theme.type.title)
                    Text(stringResource(Res.string.circle_leave_body), style = Theme.type.body)
                    GlassButton(stringResource(Res.string.circle_leave_confirm), onLeave)
                    TextAction(stringResource(Res.string.circle_leave_keep), { leaving = false })
                }
            } else TextAction(stringResource(Res.string.circle_leave), { leaving = true }, muted = true)
        }
    }
}

/** Weekday chips and a half-hour stepper; nothing is saved until Save. */
@Composable
private fun ReminderPicker(day: Int, time: LocalTime, onSave: (Int, LocalTime) -> Unit, onCancel: () -> Unit) {
    var d by remember { mutableStateOf(day) }
    var minutes by remember { mutableStateOf(time.hour * 60 + time.minute) }
    Column(Modifier.fillMaxWidth().glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
        (1..7).chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(JarDims.tight)) { row.forEach { n -> ChoiceChip(stringResource(weekday(n)), d == n, { d = n }) } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(JarDims.tight), verticalAlignment = Alignment.CenterVertically) {
            GlassButton(stringResource(Res.string.circle_reminder_earlier), { minutes = (minutes - STEP + DAY) % DAY }, Modifier.weight(1f))
            Text(LocalTime(minutes / 60, minutes % 60).toString().take(5), style = Theme.type.title)
            GlassButton(stringResource(Res.string.circle_reminder_later), { minutes = (minutes + STEP) % DAY }, Modifier.weight(1f))
        }
        PrimaryButton(stringResource(Res.string.circle_reminder_save), { onSave(d, LocalTime(minutes / 60, minutes % 60)) })
        TextAction(stringResource(Res.string.circle_reminder_cancel), onCancel)
    }
}

private const val STEP = 30
private const val DAY = 24 * 60

@Composable
private fun JarCard(jar: Jar, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.defaultMinSize(minHeight = 96.dp).glass(CardShape).clickable(role = Role.Button, onClick = onClick).padding(JarDims.panePad),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(jar.kind.palette().color, CircleShape))
            Text(jar.kind.label(), style = Theme.type.title)
        }
        Text(jar.visibility.who(), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
    }
}

private fun weekday(n: Int) = when (n) {
    1 -> Res.string.weekday_1; 2 -> Res.string.weekday_2; 3 -> Res.string.weekday_3; 4 -> Res.string.weekday_4
    5 -> Res.string.weekday_5; 6 -> Res.string.weekday_6; else -> Res.string.weekday_7
}
