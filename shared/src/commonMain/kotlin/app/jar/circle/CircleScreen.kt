package app.jar.circle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.jar.account.Notice
import app.jar.home.HomeState
import app.jar.jar.HomeJar
import app.jar.jar.JarPicture
import app.jar.jar.RenameField
import app.jar.jar.circleShareText
import app.jar.jar.isOpened
import app.jar.jar.jarLook
import app.jar.jar.memoriesInside
import app.jar.ui.clockTime
import app.jar.ui.components.ActionChip
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.BottomSheet
import app.jar.ui.components.ChoiceChip
import app.jar.ui.components.Face
import app.jar.ui.components.ICON_DELETE
import app.jar.ui.components.ICON_LEAVE
import app.jar.ui.components.ICON_NEXT
import app.jar.ui.components.ICON_PLUS
import app.jar.ui.components.ICON_RENAME
import app.jar.ui.components.LoadFailed
import app.jar.ui.components.PathIcon
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Said
import app.jar.ui.components.SoftButton
import app.jar.ui.components.TextAction
import app.jar.ui.components.loading
import app.jar.ui.components.skeleton
import app.jar.ui.memoryCount
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.title
import app.jar.ui.theme.JarDims
import app.jar.ui.title
import app.jar.ui.theme.paperCard
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.action_deleting
import jar.shared.generated.resources.action_leaving
import jar.shared.generated.resources.back
import jar.shared.generated.resources.circle_code_label
import jar.shared.generated.resources.circle_copy_code
import jar.shared.generated.resources.circle_copy_desc
import jar.shared.generated.resources.circle_invite
import jar.shared.generated.resources.circle_jars
import jar.shared.generated.resources.circle_jars_empty
import jar.shared.generated.resources.circle_jars_loading
import jar.shared.generated.resources.circle_leave
import jar.shared.generated.resources.circle_leave_alone
import jar.shared.generated.resources.circle_leave_body
import jar.shared.generated.resources.circle_leave_confirm
import jar.shared.generated.resources.circle_leave_keep
import jar.shared.generated.resources.circle_leave_title
import jar.shared.generated.resources.circle_loading
import jar.shared.generated.resources.circle_new_jar
import jar.shared.generated.resources.circle_reminder
import jar.shared.generated.resources.circle_reminder_cancel
import jar.shared.generated.resources.circle_reminder_earlier
import jar.shared.generated.resources.circle_reminder_label
import jar.shared.generated.resources.circle_reminder_later
import jar.shared.generated.resources.circle_reminder_save
import jar.shared.generated.resources.circle_remove_body
import jar.shared.generated.resources.circle_remove_confirm
import jar.shared.generated.resources.circle_remove_desc
import jar.shared.generated.resources.circle_remove_hint
import jar.shared.generated.resources.circle_remove_title
import jar.shared.generated.resources.circles_name_label
import jar.shared.generated.resources.home_open_jar
import jar.shared.generated.resources.home_status_opened
import jar.shared.generated.resources.jar_cancel
import jar.shared.generated.resources.jar_inside_none
import jar.shared.generated.resources.jar_who_count
import jar.shared.generated.resources.offline_last_seen
import jar.shared.generated.resources.opened_you
import jar.shared.generated.resources.sheet_circle_delete
import jar.shared.generated.resources.sheet_circle_delete_body
import jar.shared.generated.resources.sheet_circle_delete_confirm
import jar.shared.generated.resources.sheet_circle_delete_title
import jar.shared.generated.resources.sheet_circle_new_code
import jar.shared.generated.resources.sheet_circle_new_code_body
import jar.shared.generated.resources.sheet_circle_new_code_confirm
import jar.shared.generated.resources.sheet_circle_new_code_title
import jar.shared.generated.resources.sheet_circle_rename
import jar.shared.generated.resources.sheet_circle_save
import jar.shared.generated.resources.weekday_1
import jar.shared.generated.resources.weekday_2
import jar.shared.generated.resources.weekday_3
import jar.shared.generated.resources.weekday_4
import jar.shared.generated.resources.weekday_5
import jar.shared.generated.resources.weekday_6
import jar.shared.generated.resources.weekday_7
import kotlin.time.Instant
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource

/** What the group screen asks about in a sheet. */
private sealed interface Ask {
    data object Rename : Ask
    data object NewCode : Ask
    data object Delete : Ask
    data object Leave : Ask
    data object Reminder : Ask
    data class Remove(val who: Member) : Ask
}

/** One group: its people, its jars (from Home's list, [home]), its reminder and code, and what can be done with it. */
@Composable
fun CircleContent(
    circle: Circle,
    state: CircleState,
    home: HomeState,
    /** The signed-in user: the maker (circle.createdBy) can rename, delete, make a new code and remove people. */
    me: String,
    myName: String,
    now: Instant,
    /** Why the last thing done here did not work, or what just changed. */
    notice: Notice? = null,
    /** The leave or the delete is on its way. */
    leaving: Boolean = false,
    deleting: Boolean = false,
    onBack: () -> Unit = {},
    onShare: (String) -> Unit = {},
    onCopy: (String) -> Unit = {},
    onOpenJar: (String) -> Unit = {},
    onNewJar: () -> Unit = {},
    onReminder: (Int, LocalTime) -> Unit = { _, _ -> },
    onRemove: (Member) -> Unit = {},
    onRename: (String) -> Unit = {},
    onNewCode: () -> Unit = {},
    onDelete: () -> Unit = {},
    onLeave: () -> Unit = {},
    onRetry: () -> Unit = {},
    /** Hooks the system Back button: enabled while a sheet is open, to close it. */
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
) {
    val c = Theme.colors
    var ask by remember { mutableStateOf<Ask?>(null) }
    backHandler(ask != null) { ask = null }
    val maker = circle.createdBy == me
    val shareText = circleShareText(circle, myName, now)
    val (day, time) = state.reminder ?: (circle.reminderWeekday to circle.reminderTime)
    val idle = !leaving && !deleting
    val peopleFailed = !state.loaded && state.error != null
    Backdrop {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = JarDims.listPad).padding(top = JarDims.tight, bottom = JarDims.gap).semantics { if (ask != null) hideFromAccessibility() },
            verticalArrangement = Arrangement.spacedBy(GAP),
        ) {
            BackChevron(onBack, stringResource(Res.string.back))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(GAP)) {
                Text(circle.name, Modifier.semantics { heading() }, style = Theme.type.display)
                if (state.offline || home.offline) Text(stringResource(Res.string.offline_last_seen), style = Theme.type.small.copy(color = c.inkMuted))
                if (peopleFailed) LoadFailed(state.error.text(), onRetry)
                else People(state, me, if (maker) ({ ask = Ask.Remove(it) }) else null) { onShare(shareText) }
                // One message is enough when neither could be read.
                if (home.error == null || !peopleFailed) Jars(home, home.jars.filter { it.circleId == circle.id }, now, onOpenJar, onRetry)
                Column(Modifier.fillMaxWidth().paperCard()) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = JarDims.touch).clickable(role = Role.Button) { ask = Ask.Reminder }.padding(horizontal = 14.dp, vertical = 4.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(Res.string.circle_reminder_label), Modifier.padding(end = 8.dp), style = Theme.type.body)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(Res.string.circle_reminder, stringResource(weekday(day)), clockTime(time)), style = muted())
                                PathIcon(ICON_NEXT, c.inkMuted, 16.dp)
                            }
                        }
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(Res.string.circle_code_label), style = Theme.type.body)
                            Text(circle.code, style = muted())
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ActionChip(stringResource(Res.string.circle_copy_code), { onCopy(circle.code) }, description = stringResource(Res.string.circle_copy_desc))
                            if (maker) ActionChip(stringResource(Res.string.sheet_circle_new_code), { ask = Ask.NewCode }, enabled = idle)
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (maker) {
                        ActionChip(stringResource(Res.string.sheet_circle_rename), { ask = Ask.Rename }, enabled = idle) { PathIcon(ICON_RENAME, it, 15.dp) }
                        ActionChip(stringResource(if (deleting) Res.string.action_deleting else Res.string.sheet_circle_delete), { ask = Ask.Delete }, color = c.danger, enabled = idle) { PathIcon(ICON_DELETE, it, 15.dp) }
                    }
                    ActionChip(stringResource(if (leaving) Res.string.action_leaving else Res.string.circle_leave), { ask = Ask.Leave }, color = c.danger, enabled = idle) { PathIcon(ICON_LEAVE, it, 15.dp) }
                }
            }
            // Beside the button, so it is seen wherever the page is scrolled.
            notice?.let { Said(it.text()) }
            PrimaryButton(stringResource(Res.string.circle_new_jar), onNewJar, icon = { PathIcon(ICON_PLUS, it, 17.dp, 2.4f) })
        }
        ask?.let { a ->
            fun close() { ask = null }
            AskSheet(
                a, circle, alone = state.loaded && state.members.all { it.userId == me }, day, time, ::close,
                { name -> onRename(name); close() }, { onNewCode(); close() }, { onDelete(); close() }, { onLeave(); close() },
                { d, t -> onReminder(d, t); close() }, { who -> onRemove(who); close() },
            )
        }
    }
}

private val GAP = 14.dp

@Composable
private fun muted() = Theme.type.body.copy(fontSize = 14.sp, color = Theme.colors.inkMuted)

/** Everyone as a dot with their name, me first, then a dot that invites: six to a row. [onPick] is the maker's, for anyone but themselves. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun People(state: CircleState, me: String, onPick: ((Member) -> Unit)?, onInvite: () -> Unit) {
    val c = Theme.colors
    // Cells grow with the text, so a name keeps its room; the six to a row then wrap sooner.
    val cell = 48.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    // Names too long for their place under the dot, and the one tapped to be read whole.
    val cut = remember { mutableStateMapOf<String, Boolean>() }
    var whole by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // 5 dp spare: eleven sizes rounded up to whole pixels must still fit.
            val gap = ((maxWidth - 5.dp - cell * PER_ROW) / (PER_ROW - 1)).coerceIn(6.dp, 14.dp)
            FlowRow(Modifier.let { if (state.loaded) it else it.loading(stringResource(Res.string.circle_loading)) }, horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = PER_ROW) {
                if (!state.loaded) repeat(3) {
                    Cell(Modifier.width(cell)) {
                        Box(Modifier.size(40.dp).skeleton(CircleShape))
                        Box(Modifier.size(34.dp, 10.dp).skeleton())
                    }
                } else {
                    state.members.sortedBy { it.userId != me }.forEach { m ->
                        val remove = stringResource(Res.string.circle_remove_desc, m.displayName)
                        val pick = onPick?.takeIf { m.userId != me }
                        Cell(
                            when {
                                // The question it opens has the whole name.
                                pick != null -> Modifier.width(cell).clickable(onClickLabel = remove, role = Role.Button) { pick(m) }
                                cut[m.userId] == true -> Modifier.width(cell).clickable { whole = m.displayName.takeIf { it != whole } }
                                else -> Modifier.width(cell)
                            },
                        ) {
                            Face(m.avatar, m.displayName)
                            CellName(if (m.userId == me) stringResource(Res.string.opened_you) else m.displayName) { cut[m.userId] = it }
                        }
                    }
                    Cell(Modifier.width(cell).clickable(role = Role.Button, onClick = onInvite)) {
                        val ring = c.ink.copy(alpha = 0.5f)
                        Box(
                            Modifier.size(40.dp).drawBehind {
                                val w = 1.dp.toPx()
                                drawCircle(ring, (size.minDimension - w) / 2, Offset(size.width / 2, size.height / 2), style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                            },
                            contentAlignment = Alignment.Center,
                        ) { PathIcon(ICON_PLUS, c.ink, 16.dp) }
                        Text(stringResource(Res.string.circle_invite), style = Theme.type.small.copy(fontSize = 12.sp, lineHeight = 16.sp))
                    }
                }
            }
        }
        whole?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Theme.type.body) }
        if (onPick != null && state.members.any { it.userId != me }) Text(stringResource(Res.string.circle_remove_hint), style = Theme.type.small.copy(fontSize = 12.sp, color = c.inkMuted))
    }
}

private const val PER_ROW = 6

@Composable
private fun Cell(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.heightIn(min = 60.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)

@Composable
private fun CellName(name: String, onCut: (Boolean) -> Unit) = Text(
    name, style = Theme.type.small.copy(fontSize = 12.sp, lineHeight = 16.sp, color = Theme.colors.inkMuted, textAlign = TextAlign.Center),
    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, onTextLayout = { onCut(it.isLineEllipsized(0)) },
)

@Composable
private fun Jars(home: HomeState, jars: List<HomeJar>, now: Instant, onOpenJar: (String) -> Unit, onRetry: () -> Unit) {
    val card = Modifier.fillMaxWidth().paperCard().padding(horizontal = 14.dp, vertical = 12.dp)
    if (home.loading && jars.isEmpty()) return Column(card.loading(stringResource(Res.string.circle_jars_loading)), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.height(22.dp), contentAlignment = Alignment.CenterStart) { Box(Modifier.size(130.dp, 14.dp).skeleton()) }
        repeat(2) {
            Row(Modifier.fillMaxWidth().height(60.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp, 46.dp).skeleton(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(0.6f).height(14.dp).skeleton())
                    Box(Modifier.fillMaxWidth(0.8f).height(11.dp).skeleton())
                }
            }
        }
    }
    Column(card, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.circle_jars), Modifier.weight(1f).semantics { heading() }, style = Theme.type.body.copy(fontWeight = FontWeight.SemiBold))
            if (jars.isNotEmpty()) Text(jars.size.toString(), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
        }
        if (home.jars.isEmpty() && home.error != null) LoadFailed(home.error.text(), onRetry)
        else if (jars.isEmpty()) Text(stringResource(Res.string.circle_jars_empty), style = muted())
        jars.forEach { JarRow(it, now) { onOpenJar(it.id) } }
    }
}

@Composable
private fun JarRow(jar: HomeJar, now: Instant, onOpen: () -> Unit) {
    val count = jar.memoriesInside(now)
    val title = jar.title()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClickLabel = stringResource(Res.string.home_open_jar, title), role = Role.Button, onClick = onOpen),
        horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        JarPicture(count, jarLook(jar.id), "", Modifier.width(42.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Theme.type.body.copy(fontWeight = FontWeight.SemiBold))
            Text(
                if (jar.isOpened(now)) stringResource(Res.string.jar_who_count, stringResource(Res.string.home_status_opened), memoryCount(count)) else if (count == 0) stringResource(Res.string.jar_inside_none) else memoryCount(count),
                style = Theme.type.small.copy(color = Theme.colors.inkMuted),
            )
        }
        PathIcon(ICON_NEXT, Theme.colors.inkMuted, 18.dp)
    }
}

@Composable
private fun BoxScope.AskSheet(
    ask: Ask, circle: Circle, alone: Boolean, day: Int, time: LocalTime, onClose: () -> Unit,
    onRename: (String) -> Unit, onNewCode: () -> Unit, onDelete: () -> Unit, onLeave: () -> Unit,
    onReminder: (Int, LocalTime) -> Unit, onRemove: (Member) -> Unit,
) = BottomSheet(onClose) {
    when (ask) {
        Ask.Rename -> {
            var name by remember { mutableStateOf(circle.name) }
            RenameField(name, { name = it }, stringResource(Res.string.circles_name_label))
            PrimaryButton(stringResource(Res.string.sheet_circle_save), { onRename(name.trim()) }, enabled = name.trim().length >= MIN_NAME)
            Cancel(stringResource(Res.string.jar_cancel), onClose)
        }
        Ask.NewCode -> Question(
            stringResource(Res.string.sheet_circle_new_code_title), stringResource(Res.string.sheet_circle_new_code_body),
            stringResource(Res.string.sheet_circle_new_code_confirm), stringResource(Res.string.jar_cancel), onNewCode, onClose,
        )
        Ask.Delete -> Question(
            stringResource(Res.string.sheet_circle_delete_title, circle.name), stringResource(Res.string.sheet_circle_delete_body),
            stringResource(Res.string.sheet_circle_delete_confirm), stringResource(Res.string.jar_cancel), onDelete, onClose,
        )
        Ask.Leave -> Question(
            stringResource(Res.string.circle_leave_title, circle.name), stringResource(if (alone) Res.string.circle_leave_alone else Res.string.circle_leave_body),
            stringResource(Res.string.circle_leave_confirm), stringResource(Res.string.circle_leave_keep), onLeave, onClose,
        )
        is Ask.Remove -> Question(
            stringResource(Res.string.circle_remove_title, ask.who.displayName, circle.name), stringResource(Res.string.circle_remove_body),
            stringResource(Res.string.circle_remove_confirm), stringResource(Res.string.jar_cancel), { onRemove(ask.who) }, onClose,
        )
        Ask.Reminder -> ReminderPicker(day, time, onReminder, onClose)
    }
}

/** The shortest group name the server takes. */
const val MIN_NAME = 2

@Composable
private fun ColumnScope.Question(title: String, body: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) {
    Text(title, style = Theme.type.title)
    Text(body, style = Theme.type.body)
    SoftButton(yes, onYes)
    Cancel(no, onNo)
}

@Composable
private fun ColumnScope.Cancel(text: String, onClick: () -> Unit) = TextAction(text, onClick, Modifier.align(Alignment.CenterHorizontally))

/** Weekday chips and a half-hour stepper; nothing is saved until Save. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.ReminderPicker(day: Int, time: LocalTime, onSave: (Int, LocalTime) -> Unit, onCancel: () -> Unit) {
    var d by remember { mutableIntStateOf(day) }
    var minutes by remember { mutableIntStateOf(time.hour * 60 + time.minute) }
    Text(stringResource(Res.string.circle_reminder_label), style = Theme.type.title)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (1..7).forEach { n -> ChoiceChip(stringResource(weekday(n)), d == n, { d = n }) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        ActionChip(stringResource(Res.string.circle_reminder_earlier), { minutes = (minutes - STEP + DAY) % DAY })
        Text(clockTime(LocalTime(minutes / 60, minutes % 60)), style = Theme.type.title)
        ActionChip(stringResource(Res.string.circle_reminder_later), { minutes = (minutes + STEP) % DAY })
    }
    PrimaryButton(stringResource(Res.string.circle_reminder_save), { onSave(d, LocalTime(minutes / 60, minutes % 60)) })
    Cancel(stringResource(Res.string.circle_reminder_cancel), onCancel)
}

private const val STEP = 30
private const val DAY = 24 * 60

private fun weekday(n: Int) = when (n) {
    1 -> Res.string.weekday_1; 2 -> Res.string.weekday_2; 3 -> Res.string.weekday_3; 4 -> Res.string.weekday_4
    5 -> Res.string.weekday_5; 6 -> Res.string.weekday_6; else -> Res.string.weekday_7
}
