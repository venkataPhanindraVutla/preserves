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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.note.EditableNote
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.components.ActionChip
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CornerSun
import app.jar.ui.components.ICON_DELETE
import app.jar.ui.components.ICON_INVITE
import app.jar.ui.components.ICON_LEAVE
import app.jar.ui.components.ICON_PLUS
import app.jar.ui.components.ICON_RENAME
import app.jar.ui.components.LoadFailed
import app.jar.ui.components.PathIcon
import app.jar.ui.components.PersonDot
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Said
import app.jar.ui.components.TextAction
import app.jar.ui.components.loading
import app.jar.ui.components.skeleton
import app.jar.ui.label
import app.jar.ui.noteCount
import app.jar.ui.openingDate
import app.jar.ui.openingDay
import app.jar.ui.prompt
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.glass
import app.jar.ui.theme.paperCard
import app.jar.ui.whoLine
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** How full the jar looks: a shared jar fills with everyone's notes, a private one with mine. 1 is a full jar. */
fun jarLevel(jar: Jar, summary: JarSummary) = jarLevel(if (jar.visibility == Visibility.Private) summary.myNotes else summary.totalNotes)

/**
 * The sealed jar: who wrote and how many, never a note's words. [model]'s ticker runs in the scope it was built with,
 * so build it in a per-screen scope. [onDrop] and [onEdit] open the note sheet.
 */
@Composable
fun JarScreen(model: JarModel, me: String, myName: String, onBack: () -> Unit, onDrop: () -> Unit, onEdit: (EditableNote) -> Unit, onShare: (String) -> Unit, onEditDraft: (app.jar.note.NoteDraft) -> Unit = {}, onLeft: () -> Unit = {}, circle: app.jar.circle.Circle? = null, backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> }, onSheet: (Boolean) -> Unit = {}, partner: String? = null, openedBefore: Boolean = false, onCopy: (String) -> Unit = {}) {
    val state by model.state.collectAsStateWithLifecycle()
    JarContent(state, me, myName, onBack, onDrop, onEdit, model::delete, model::undo, onShare, onEditDraft, model::rename, { model.leave(onLeft) }, circle, backHandler, onSheet, partner, model::retry, openedBefore, onCopy, model::deleteRefused)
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
    val scroll = rememberScrollState()
    Backdrop({ CornerSun(scroll) }) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = JarDims.listPad).padding(top = JarDims.tight, bottom = JarDims.gap).semantics { if (asking) hideFromAccessibility() },
            verticalArrangement = Arrangement.spacedBy(GAP),
        ) {
            Row(Modifier.offset(x = (-14).dp)) { BackChevron(onBack, stringResource(Res.string.back), c.ink) }
            Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(GAP)) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        // Clear of the sun, which a long name would run into.
                        jar.name ?: jar.kind.label(), Modifier.padding(end = 56.dp).semantics { heading() },
                        style = Theme.type.title.copy(fontSize = 30.sp, lineHeight = 33.sp, fontWeight = FontWeight.SemiBold),
                    )
                    Text(detailLine(jar, circle?.name, friend, state.now), style = Theme.type.body.copy(fontSize = 14.sp, lineHeight = 20.sp, color = c.inkMuted))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // A circle jar shares its circle's link; with the circle not loaded yet there is nothing to send.
                        if (jar.visibility == Visibility.Circle && circleShare != null) ActionChip(stringResource(Res.string.jar_action_invite), { onShare(circleShare) }, enabled = !state.leaving) { PathIcon(ICON_INVITE, it, 15.dp) }
                        if (jar.createdBy != null && jar.createdBy == me) ActionChip(stringResource(Res.string.jar_action_rename), { sheet = JarSheet.Rename }, enabled = !state.leaving) { PathIcon(ICON_RENAME, it, 15.dp) }
                        val leave = when {
                            onlyMe -> if (state.leaving) Res.string.action_deleting else Res.string.jar_action_delete
                            else -> if (state.leaving) Res.string.action_leaving else Res.string.jar_action_leave
                        }
                        ActionChip(stringResource(leave), { sheet = JarSheet.Leave }, color = c.terracottaText, enabled = !state.leaving) {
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
                val notes = state.summary?.let { if (jar.visibility == Visibility.Private) it.myNotes else it.totalNotes } ?: 0
                // Above the jar, so "Try again" is in view on a small screen with large text.
                if (failed) InsideCard(state, me, notes, waiting, openedBefore, onRetry)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    // A new picture once the counts are in: notes that were already there do not play a drop.
                    key(state.summary == null) {
                        JarArt(
                            state.summary?.let { jarLevel(jar, it) } ?: 0f, jar.kind.label(),
                            if (notes == 0) stringResource(Res.string.jar_art_sealed) else stringResource(Res.string.jar_art_description, noteCount(notes)),
                            Modifier.width(if (waiting) 140.dp else 124.dp),
                        )
                    }
                }
                Text(jar.kind.prompt(duo).first, Modifier.fillMaxWidth().offset(y = (-4).dp), style = Theme.type.accent.copy(fontSize = 21.sp, lineHeight = 25.sp, textAlign = TextAlign.Center))
                if (!failed) InsideCard(state, me, notes, waiting, openedBefore, onRetry)
                if (state.pendingDrafts > 0) {
                    Text(
                        stringResource(Res.string.pending_chip, state.pendingDrafts),
                        Modifier.glass(PillShape, lift = false).padding(horizontal = JarDims.gap, vertical = JarDims.tight),
                        style = Theme.type.small,
                    )
                }
                EditableNotes(state.editable, state.now, onEdit, onDelete, drafts = state.drafts, onEditDraft = onEditDraft)
                RefusedNotes(state.refused, onCopy) { dropping = it }
            }
            if (state.deleted != null) {
                Row(Modifier.fillMaxWidth().glass(PillShape, lift = false).padding(start = JarDims.gap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(Res.string.note_deleted), style = Theme.type.body)
                    TextAction(stringResource(Res.string.note_undo), onUndo)
                }
            }
            // Beside the button, so it is seen wherever the page is scrolled.
            state.error?.let { Said(it.text()) }
            PrimaryButton(
                stringResource(Res.string.jar_add_note), onDrop, enabled = !state.notStarted,
                icon = { PathIcon(ICON_PLUS, it, 17.dp, 2.4f) },
            )
        }
        sheet?.let { JarMenu(it, jar, onlyMe, maybeOnlyMe = duo && state.readers.isEmpty() && friend == null, alone, openingDay(state.now), onRename, onLeave, ::close) }
        dropping?.let { d -> DeleteRefused({ onDeleteRefused(d); close() }, ::close) }
    }
}

private val GAP = 14.dp

/** "Worries · Sunday Gang · opens 31 December, 8 pm". A jar with no name already has its kind as its title, and a group not loaded yet is left out. */
@Composable
private fun detailLine(jar: Jar, group: String?, friend: String?, now: kotlin.time.Instant): String {
    val opens = openingDate(maxOf(now, Openings.start))
    if (jar.name == null && jar.visibility == Visibility.Circle && group == null) return stringResource(Res.string.jar_who_opens_first, opens)
    return stringResource(Res.string.jar_who_join, whoLine(jar.kind, jar.name != null, jar.visibility, group, friend), stringResource(Res.string.jar_who_opens, opens))
}

/** How many notes are inside and who wrote them; placeholders until that loads, or why it did not. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InsideCard(state: JarState, me: String, notes: Int, waiting: Boolean, openedBefore: Boolean, onRetry: () -> Unit) {
    val muted = Theme.type.small.copy(color = Theme.colors.inkMuted)
    if (state.summary == null && state.loadError == null) return InsideLoading(when (state.jar.visibility) { Visibility.Private -> 0; Visibility.Duo -> 2; Visibility.Circle -> 3 })
    InsidePane {
        if (state.summary != null) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (notes == 0) stringResource(if (openedBefore) Res.string.jar_inside_none_again else Res.string.jar_inside_none) else stringResource(Res.string.jar_inside, noteCount(notes)),
                    Modifier.padding(end = 10.dp).semantics { heading() }, style = Theme.type.body.copy(fontWeight = FontWeight.SemiBold),
                )
                // Once what was inside has been read, an empty jar has nothing sealed in it.
                if (waiting || notes > 0 || !openedBefore) Text(stringResource(if (waiting) Res.string.jar_start_before else Res.string.jar_sealed), style = muted)
            }
            if (state.jar.visibility.isShared) {
                state.streaks.sortedBy { it.userId != me }.forEachIndexed { i, s ->
                    PersonRow(if (s.userId == me) stringResource(Res.string.opened_you) else s.displayName, if (s.notes == 0) stringResource(if (openedBefore) Res.string.jar_notes_none_again else Res.string.jar_notes_none) else noteCount(s.notes)) { PersonDot(s.displayName, i) }
                }
                if (waiting) PersonRow(stringResource(Res.string.jar_friend), stringResource(Res.string.jar_friend_missing)) {
                    NobodyDot { Text("?", style = Theme.type.small.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)) }
                }
                // Their notes stay in the jar, so without this row the numbers would not add up.
                val left = notes - state.streaks.sumOf { it.notes }
                if (left > 0) PersonRow(stringResource(Res.string.jar_left_people), noteCount(left)) { NobodyDot { PathIcon(ICON_LEAVE, Theme.colors.ink, 15.dp) } }
            }
        }
        state.loadError?.let { LoadFailed(it.text(), onRetry) }
    }
}

@Composable
private fun InsidePane(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().paperCard().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)

@Composable
private fun NobodyDot(mark: @Composable () -> Unit) =
    Box(Modifier.size(32.dp).background(Theme.colors.ink.copy(alpha = 0.18f), CircleShape).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { mark() }

@Composable
private fun PersonRow(name: String, count: String, dot: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        dot()
        Text(name, Modifier.weight(1f), style = Theme.type.body.copy(fontWeight = FontWeight.Medium))
        Text(count, style = Theme.type.body.copy(fontSize = 14.sp, color = Theme.colors.inkMuted))
    }
}

/** The card's placeholders, with as many [people] as the jar is likely to have. */
@Composable
private fun InsideLoading(people: Int) = InsidePane(Modifier.loading(stringResource(Res.string.jar_loading))) {
    Box(Modifier.height(22.dp), contentAlignment = Alignment.CenterStart) { Box(Modifier.size(130.dp, 14.dp).skeleton()) }
    repeat(people) { i ->
        Row(Modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).skeleton(CircleShape))
            Box(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth(listOf(0.40f, 0.52f, 0.46f)[i]).height(13.dp).skeleton()) }
            Box(Modifier.size(56.dp, 12.dp).skeleton())
        }
    }
}

/** A jar this phone has never seen (a reminder for a new one): its shape while it is fetched, or why it did not come. */
@Composable
fun JarOpening(failed: Boolean, onRetry: () -> Unit, onBack: () -> Unit) {
    Backdrop({ CornerSun() }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = JarDims.listPad).padding(top = JarDims.tight), verticalArrangement = Arrangement.spacedBy(GAP)) {
            Row(Modifier.offset(x = (-14).dp)) { BackChevron(onBack, stringResource(Res.string.back), Theme.colors.ink) }
            if (failed) LoadFailed(stringResource(Res.string.jar_open_failed), onRetry)
            else Column(Modifier.loading(stringResource(Res.string.jar_opening)), verticalArrangement = Arrangement.spacedBy(GAP)) {
                Box(Modifier.size(210.dp, 26.dp).skeleton())
                Box(Modifier.size(160.dp, 12.dp).skeleton())
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { JarArt(0f, "", "", Modifier.width(124.dp)) }
                InsideLoading(2)
            }
        }
    }
}

/** The kind's prompt as a display heading with its one serif accent word. */
@Composable
fun PromptHeading(kind: app.jar.note.JarKind, modifier: Modifier = Modifier, friend: Boolean = false) {
    val (prompt, accent) = kind.prompt(friend)
    val type = Theme.type
    val at = prompt.indexOf(accent, ignoreCase = true)
    Text(
        buildAnnotatedString {
            if (at < 0) append(prompt) else {
                append(prompt.substring(0, at))
                withStyle(SpanStyle(fontFamily = type.accent.fontFamily, fontStyle = type.accent.fontStyle, fontSize = type.accent.fontSize)) { append(prompt.substring(at, at + accent.length)) }
                append(prompt.substring(at + accent.length))
            }
        },
        style = type.display,
        modifier = modifier.semantics { heading() },
    )
}
