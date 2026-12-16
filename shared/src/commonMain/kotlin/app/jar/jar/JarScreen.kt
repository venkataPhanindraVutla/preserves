package app.jar.jar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.note.EditableNote
import app.jar.note.Visibility
import app.jar.ui.components.ActionChip
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.Face
import app.jar.ui.components.ICON_DELETE
import app.jar.ui.components.ICON_INVITE
import app.jar.ui.components.ICON_LEAVE
import app.jar.ui.components.ICON_LOCK
import app.jar.ui.components.ICON_PLUS
import app.jar.ui.components.ICON_RENAME
import app.jar.ui.components.LoadFailed
import app.jar.ui.components.PathIcon
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Said
import app.jar.ui.components.Shelf
import app.jar.ui.components.TextAction
import app.jar.ui.components.loading
import app.jar.ui.components.skeleton
import app.jar.ui.memoryCount
import app.jar.ui.openingDate
import app.jar.ui.openingDay
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.paperCard
import app.jar.ui.title
import app.jar.ui.whoLine
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.action_deleting
import jar.shared.generated.resources.action_leaving
import jar.shared.generated.resources.back
import jar.shared.generated.resources.jar_action_delete
import jar.shared.generated.resources.jar_action_invite
import jar.shared.generated.resources.jar_action_leave
import jar.shared.generated.resources.jar_action_rename
import jar.shared.generated.resources.jar_add_note
import jar.shared.generated.resources.jar_art_description
import jar.shared.generated.resources.jar_art_sealed
import jar.shared.generated.resources.jar_friend
import jar.shared.generated.resources.jar_friend_missing
import jar.shared.generated.resources.jar_inside_none
import jar.shared.generated.resources.jar_inside_none_again
import jar.shared.generated.resources.jar_left_people
import jar.shared.generated.resources.jar_loading
import jar.shared.generated.resources.jar_notes_none
import jar.shared.generated.resources.jar_notes_none_again
import jar.shared.generated.resources.jar_open_failed
import jar.shared.generated.resources.jar_opening
import jar.shared.generated.resources.jar_read_past
import jar.shared.generated.resources.jar_sealed
import jar.shared.generated.resources.jar_waiting_line
import jar.shared.generated.resources.jar_who_count
import jar.shared.generated.resources.note_deleted
import jar.shared.generated.resources.note_undo
import jar.shared.generated.resources.opened_you
import jar.shared.generated.resources.pending_chip
import org.jetbrains.compose.resources.stringResource

/**
 * The sealed jar: who wrote and how many, never a note's words. [model]'s ticker runs in the scope it was built with,
 * so build it in a per-screen scope. [onDrop] and [onEdit] open the note sheet.
 */
@Composable
fun JarScreen(model: JarModel, me: String, myName: String, onBack: () -> Unit, onDrop: () -> Unit, onEdit: (EditableNote) -> Unit, onShare: (String) -> Unit, onEditDraft: (app.jar.note.NoteDraft) -> Unit = {}, onLeft: () -> Unit = {}, circle: app.jar.circle.Circle? = null, backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> }, onSheet: (Boolean) -> Unit = {}, partner: String? = null, openedBefore: Boolean = false, onCopy: (String) -> Unit = {}, onReadPast: (() -> Unit)? = null) {
    val state by model.state.collectAsStateWithLifecycle()
    JarContent(state, me, myName, onBack, onDrop, onEdit, model::delete, model::undo, onShare, onEditDraft, model::rename, { model.leave(onLeft) }, circle, backHandler, onSheet, partner, model::retry, openedBefore, onCopy, model::deleteRefused, onReadPast)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarContent(
    state: JarState, me: String, myName: String,
    onBack: () -> Unit, onDrop: () -> Unit, onEdit: (EditableNote) -> Unit,
    onDelete: (EditableNote) -> Unit, onUndo: () -> Unit, onShare: (String) -> Unit,
    onEditDraft: (app.jar.note.NoteDraft) -> Unit = {},
    onRename: (String?) -> Unit = {},
    onLeave: () -> Unit = {},
    /** The jar's circle, for its name and invite link. */
    circle: app.jar.circle.Circle? = null,
    /** Hooks the system Back button: enabled while a sheet is open, to close it. */
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    /** Tells the caller whether a sheet is open, so it can hold off swapping this screen out. */
    onSheet: (Boolean) -> Unit = {},
    /** The friend Home last saw in a two-person jar: named until the jar itself loads, and after they have left. */
    partner: String? = null,
    onRetry: () -> Unit = {},
    /** The jar has opened before: one with nothing in it is not waiting for its first note. */
    openedBefore: Boolean = false,
    onCopy: (String) -> Unit = {},
    onDeleteRefused: (app.jar.note.NoteDraft) -> Unit = {},
    /** It has opened before, and this reads what did. */
    onReadPast: (() -> Unit)? = null,
) {
    val c = Theme.colors
    var sheet by remember { mutableStateOf<JarSheet?>(null) }
    var dropping by remember { mutableStateOf<app.jar.note.NoteDraft?>(null) }
    val asking = sheet != null || dropping != null
    fun close() { sheet = null; dropping = null }
    LaunchedEffect(asking) { onSheet(asking) }
    backHandler(asking, ::close)
    val jar = state.jar
    val duo = jar.visibility == Visibility.Duo
    val share = duoShareText(jar, myName, state.now)
    val circleShare = circle?.let { circleShareText(it, myName, state.now) }
    val friend = state.readers.firstOrNull { it.userId != me }?.displayName ?: partner
    // Nobody else is in it: the jar goes when I do. Who is in it now is the fresh truth; until that loads, what Home said.
    val onlyMe = jar.visibility == Visibility.Private || duo && (if (state.readers.isEmpty()) jar.leaveDeletes else state.readers.all { it.userId == me })
    // A group's jar stays when I go, for nobody if I was the last one in the group.
    val alone = jar.visibility == Visibility.Circle && (if (state.streaks.isEmpty()) jar.memberCount == 1 else state.streaks.all { it.userId == me })
    val failed = state.summary == null && state.loadError != null
    // The seat is free: nobody else is in it now, and nobody was before (an account that is gone keeps its seat).
    val waiting = duo && jar.code != null && friend == null && (if (jar.memberCount > 0) jar.memberCount < 2 else state.readers.isNotEmpty())
    val notes = state.summary?.let { if (jar.visibility == Visibility.Private) it.myNotes else it.totalNotes } ?: 0
    Backdrop {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(top = JarDims.tight, bottom = JarDims.gap).semantics { if (asking) hideFromAccessibility() },
            verticalArrangement = Arrangement.spacedBy(GAP),
        ) {
            val side = Modifier.padding(horizontal = JarDims.listPad)
            Box(side) { BackChevron(onBack, stringResource(Res.string.back)) }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                // Above the jar, so "Try again" is in view on a small screen with large text.
                if (failed) Box(side) { InsideCard(state, me, notes, waiting, openedBefore, onRetry) }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Shelf(Modifier.padding(top = BIG_JAR * 1.3f - 16.dp))
                    // A new picture once the counts are in: memories that were already there do not drop in again.
                    key(state.summary == null) {
                        JarPicture(
                            notes, jarLook(jar.id), if (notes == 0) stringResource(Res.string.jar_art_sealed) else stringResource(Res.string.jar_art_description, memoryCount(notes)),
                            Modifier.width(BIG_JAR),
                        )
                    }
                }
                Column(side.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(GAP)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(jar.title(), Modifier.semantics { heading() }, style = Theme.type.display.copy(textAlign = TextAlign.Center))
                        val who = whoLine(jar.visibility, circle?.name, friend)
                        val inside = if (state.summary == null) null else if (notes == 0) stringResource(if (openedBefore) Res.string.jar_inside_none_again else Res.string.jar_inside_none) else memoryCount(notes)
                        listOfNotNull(who, inside).takeIf { it.isNotEmpty() }?.let { Text(if (it.size == 2) stringResource(Res.string.jar_who_count, it[0], it[1]) else it[0], style = Theme.type.body.copy(color = c.inkMuted, textAlign = TextAlign.Center)) }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                            // A group's jar shares the group's link; with the group not loaded yet there is nothing to send.
                            if (jar.visibility == Visibility.Circle && circleShare != null) ActionChip(stringResource(Res.string.jar_action_invite), { onShare(circleShare) }, enabled = !state.leaving) { PathIcon(ICON_INVITE, it, 15.dp) }
                            if (jar.createdBy != null && jar.createdBy == me) ActionChip(stringResource(Res.string.jar_action_rename), { sheet = JarSheet.Rename }, enabled = !state.leaving) { PathIcon(ICON_RENAME, it, 15.dp) }
                            val leave = when {
                                onlyMe -> if (state.leaving) Res.string.action_deleting else Res.string.jar_action_delete
                                else -> if (state.leaving) Res.string.action_leaving else Res.string.jar_action_leave
                            }
                            ActionChip(stringResource(leave), { sheet = JarSheet.Leave }, color = c.danger, enabled = !state.leaving) {
                                PathIcon(if (onlyMe) ICON_DELETE else ICON_LEAVE, it, 15.dp)
                            }
                        }
                    }
                    // The code stays here, so a cancelled share sheet never loses it.
                    if (waiting) Row(
                        Modifier.fillMaxWidth().paperCard().padding(start = 14.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val code = jar.code.orEmpty()
                        val line = stringResource(Res.string.jar_waiting_line, code)
                        Text(
                            buildAnnotatedString {
                                append(line)
                                line.lastIndexOf(code).let { if (it >= 0) addStyle(SpanStyle(fontWeight = FontWeight.SemiBold, letterSpacing = 0.06.em), it, it + code.length) }
                            },
                            Modifier.weight(1f).padding(vertical = 6.dp), style = Theme.type.body.copy(fontSize = 14.sp, lineHeight = 19.sp),
                        )
                        ActionChip(stringResource(Res.string.jar_action_invite), { onShare(share) })
                    }
                    if (!failed) InsideCard(state, me, notes, waiting, openedBefore, onRetry)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        PathIcon(ICON_LOCK, c.inkMuted, 16.dp)
                        Text(stringResource(Res.string.jar_sealed, openingDate()), style = Theme.type.small.copy(fontSize = 15.sp, color = c.inkMuted))
                    }
                    if (onReadPast != null) TextAction(stringResource(Res.string.jar_read_past), onReadPast, Modifier.align(Alignment.CenterHorizontally))
                    if (state.pendingDrafts > 0) Text(stringResource(Res.string.pending_chip, state.pendingDrafts), Modifier.align(Alignment.CenterHorizontally), style = Theme.type.small.copy(color = c.inkMuted))
                    EditableNotes(state.editable, state.now, onEdit, onDelete, drafts = state.drafts, onEditDraft = onEditDraft)
                    RefusedNotes(state.refused, onCopy) { dropping = it }
                }
            }
            if (state.deleted != null) {
                Row(side.fillMaxWidth().paperCard(PillShape).padding(start = JarDims.gap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(Res.string.note_deleted), style = Theme.type.body)
                    TextAction(stringResource(Res.string.note_undo), onUndo)
                }
            }
            // Beside the button, so it is seen wherever the page is scrolled.
            state.error?.let { Said(it.text(), side) }
            PrimaryButton(
                stringResource(Res.string.jar_add_note), onDrop, side, enabled = !state.notStarted,
                icon = { PathIcon(ICON_PLUS, it, 17.dp, 2.4f) },
            )
        }
        sheet?.let { JarMenu(it, jar, onlyMe, maybeOnlyMe = duo && state.readers.isEmpty() && friend == null, alone, openingDay(), onRename, onLeave, ::close) }
        dropping?.let { d -> DeleteRefused({ onDeleteRefused(d); close() }, ::close) }
    }
}

private val GAP = 14.dp
private val BIG_JAR = 200.dp

/** Who is in it and how much each has added; placeholders until that loads, or why it did not. A jar of one's own has nothing to say here. */
@Composable
private fun InsideCard(state: JarState, me: String, notes: Int, waiting: Boolean, openedBefore: Boolean, onRetry: () -> Unit) {
    if (state.summary == null && state.loadError == null) { if (state.jar.visibility.isShared) InsideLoading(if (state.jar.visibility == Visibility.Duo) 2 else 3); return }
    val people = state.summary != null && state.jar.visibility.isShared
    if (!people && state.loadError == null) return
    InsidePane {
        if (people) {
            state.streaks.sortedBy { it.userId != me }.forEach { s ->
                PersonRow(if (s.userId == me) stringResource(Res.string.opened_you) else s.displayName, if (s.notes == 0) stringResource(if (openedBefore) Res.string.jar_notes_none_again else Res.string.jar_notes_none) else memoryCount(s.notes)) { Face(s.avatar, s.displayName) }
            }
            if (waiting) PersonRow(stringResource(Res.string.jar_friend), stringResource(Res.string.jar_friend_missing)) {
                NobodyDot { Text("?", style = Theme.type.small.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)) }
            }
            // Theirs stay in the jar, so without this row the numbers would not add up.
            val left = notes - state.streaks.sumOf { it.notes }
            if (left > 0) PersonRow(stringResource(Res.string.jar_left_people), memoryCount(left)) { NobodyDot { PathIcon(ICON_LEAVE, Theme.colors.ink, 15.dp) } }
        }
        state.loadError?.let { LoadFailed(it.text(), onRetry) }
    }
}

@Composable
private fun InsidePane(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().paperCard().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)

@Composable
private fun NobodyDot(mark: @Composable () -> Unit) =
    Box(Modifier.size(40.dp).background(Theme.colors.ink.copy(alpha = 0.18f), CircleShape).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { mark() }

@Composable
private fun PersonRow(name: String, count: String, dot: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        dot()
        Text(name, Modifier.weight(1f), style = Theme.type.body.copy(fontWeight = FontWeight.Medium))
        Text(count, style = Theme.type.body.copy(fontSize = 14.sp, color = Theme.colors.inkMuted))
    }
}

/** The card's placeholders, with as many [people] as the jar is likely to have. */
@Composable
private fun InsideLoading(people: Int) = InsidePane(Modifier.loading(stringResource(Res.string.jar_loading))) {
    repeat(people) { i ->
        Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).skeleton(CircleShape))
            Box(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth(listOf(0.40f, 0.52f, 0.46f)[i]).height(13.dp).skeleton()) }
            Box(Modifier.size(56.dp, 12.dp).skeleton())
        }
    }
}

/** A jar this phone has never seen (a reminder for a new one): its shape while it is fetched, or why it did not come. */
@Composable
fun JarOpening(failed: Boolean, onRetry: () -> Unit, onBack: () -> Unit) {
    Backdrop {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(top = JarDims.tight), verticalArrangement = Arrangement.spacedBy(GAP)) {
            val side = Modifier.padding(horizontal = JarDims.listPad)
            Box(side) { BackChevron(onBack, stringResource(Res.string.back)) }
            if (failed) LoadFailed(stringResource(Res.string.jar_open_failed), onRetry, side)
            else Column(Modifier.loading(stringResource(Res.string.jar_opening)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(GAP)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Shelf(Modifier.padding(top = BIG_JAR * 1.3f - 16.dp))
                    Box(Modifier.padding(top = 36.dp).size(BIG_JAR * 0.72f, BIG_JAR * 1.3f - 50.dp).skeleton(RoundedCornerShape(40.dp)))
                }
                Box(Modifier.size(210.dp, 30.dp).skeleton())
                Box(Modifier.size(160.dp, 12.dp).skeleton())
                Box(side) { InsideLoading(2) }
            }
        }
    }
}
