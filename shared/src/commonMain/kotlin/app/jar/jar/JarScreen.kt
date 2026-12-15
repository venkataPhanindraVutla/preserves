package app.jar.jar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.note.EditableNote
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CalmShapes
import app.jar.ui.components.GlassButton
import app.jar.ui.components.KindBadge
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.TextAction
import app.jar.ui.label
import app.jar.ui.openingDay
import app.jar.ui.prompt
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

/** How full the jar looks: a shared jar fills with everyone's notes, a private one with mine. 1 is a full jar. */
fun jarLevel(jar: Jar, summary: JarSummary): Float =
    ((if (jar.visibility == Visibility.Private) summary.myNotes else summary.totalNotes) / JAR_SLOTS.toFloat()).coerceAtMost(1f)

/**
 * The sealed jar: counts, streaks and the countdown, never a note's words. [model]'s ticker runs in the scope it was built with,
 * so build it in a per-screen scope. [onDrop] and [onEdit] open the note sheet.
 */
@Composable
fun JarScreen(model: JarModel, me: String, myName: String, onBack: () -> Unit, onDrop: () -> Unit, onEdit: (EditableNote) -> Unit, onShare: (String) -> Unit, onEditDraft: (app.jar.note.NoteDraft) -> Unit = {}, onLeft: () -> Unit = {}, circle: app.jar.circle.Circle? = null) {
    val state by model.state.collectAsStateWithLifecycle()
    JarContent(state, me, myName, onBack, onDrop, onEdit, model::delete, model::undo, onShare, onEditDraft, model::rename, { model.leave(onLeft) }, circle)
}

@Composable
fun JarContent(
    state: JarState, me: String, myName: String,
    onBack: () -> Unit, onDrop: () -> Unit, onEdit: (EditableNote) -> Unit,
    onDelete: (EditableNote) -> Unit, onUndo: () -> Unit, onShare: (String) -> Unit,
    onEditDraft: (app.jar.note.NoteDraft) -> Unit = {},
    onRename: (String?) -> Unit = {},
    onLeave: () -> Unit = {},
    /** The jar's circle, for the circle invite link. */
    circle: app.jar.circle.Circle? = null,
) {
    val c = Theme.colors
    var menu by remember { mutableStateOf(false) }
    val jar = state.jar
    val summary = state.summary
    val share = duoShareText(jar, myName, state.now)
    // jar.leaveDeletes only holds for a Jar that came from Home; readers (current members) is the fresh truth, and empty (loading or offline) gets the cautious copy.
    val menuJar = if (jar.visibility == Visibility.Duo) jar.copy(leaveDeletes = state.readers.all { it.userId == me }) else jar
    // A duo whose seats are taken has nobody to invite, even after a member's account is gone.
    val duoHasRoom = if (jar.memberCount > 0) jar.memberCount < 2 else state.readers.size < 2
    val circleShare = circle?.let { circleShareText(it, myName, state.now) }
    Backdrop({ CalmShapes() }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                BackChevron(onBack, stringResource(Res.string.back), c.ink)
                KindBadge(jar.kind)
                jar.name?.let { Text(it, Modifier.weight(1f), style = Theme.type.title, maxLines = 1) } ?: Spacer(Modifier.weight(1f))
                val desc = stringResource(Res.string.jar_menu)
                Box(Modifier.size(JarDims.touch).clickable(role = Role.Button) { menu = true }.semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
                    Text("⋯", style = Theme.type.title)
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                PromptHeading(jar.kind)
                Text(whoReads(state, me), style = Theme.type.small.copy(color = c.inkMuted))
                // The art waits for the first load so it does not play a drop for notes that were already there.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (summary == null) Box(Modifier.width(JarDims.heroJar).aspectRatio(220f / 290f))
                    else {
                        val count = if (jar.visibility == Visibility.Private) summary.myNotes else summary.totalNotes
                        JarArt(
                            jarLevel(jar, summary),
                            stringResource(Res.string.jar_tag_kind, jar.kind.label(), Openings.start.toLocalDateTime(Openings.zone).year),
                            stringResource(Res.string.jar_art_description, count),
                            Modifier.width(JarDims.heroJar),
                        )
                    }
                }
                if (summary != null) {
                    Column(Modifier.fillMaxWidth().glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                        Column {
                            Text(statsLine(summary), style = Theme.type.title)
                            if (jar.visibility != Visibility.Private) {
                                Text(
                                    stringResource(if (jar.visibility == Visibility.Duo) Res.string.stat_duo_total else Res.string.stat_circle_total, summary.totalNotes),
                                    style = Theme.type.small.copy(color = c.inkMuted),
                                )
                            }
                        }
                        if (state.streaks.isNotEmpty()) StreakRow(state.streaks)
                    }
                    // A duo's code stays here, so a cancelled share sheet never loses it.
                    if (jar.visibility == Visibility.Duo && jar.code != null && duoHasRoom) {
                        Column(Modifier.fillMaxWidth().glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                            Text(stringResource(Res.string.duo_wait_title), style = Theme.type.title)
                            Text(stringResource(Res.string.duo_wait_code, jar.code), style = Theme.type.number)
                            GlassButton(stringResource(Res.string.duo_share), { onShare(share) })
                        }
                    }
                }
                if (state.pendingDrafts > 0) {
                    Text(
                        stringResource(Res.string.pending_chip, state.pendingDrafts),
                        Modifier.glass(PillShape, lift = false).padding(horizontal = JarDims.gap, vertical = JarDims.tight),
                        style = Theme.type.small,
                    )
                }
                EditableNotes(state.editable, state.now, onEdit, onDelete, drafts = state.drafts, onEditDraft = onEditDraft)
                state.error?.let { Text(it.text(), style = Theme.type.body) }
            }
            if (state.deleted != null) {
                Row(Modifier.fillMaxWidth().glass(PillShape, lift = false).padding(start = JarDims.gap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(Res.string.note_deleted), style = Theme.type.body)
                    TextAction(stringResource(Res.string.note_undo), onUndo)
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Countdown(state) }
            PrimaryButton(stringResource(Res.string.drop_button), onDrop, enabled = !state.notStarted)
        }
        if (menu) JarMenu(
            menuJar, jar.createdBy != null && jar.createdBy == me, openingDay(state.now),
            // A circle jar shares its circle's link; with the circle not loaded yet there is nothing to send.
            onInvite = { if (jar.visibility == Visibility.Duo) onShare(share) else circleShare?.let(onShare) },
            onRename = onRename, onLeave = onLeave, onClose = { menu = false },
        )
    }
}

/** The kind's prompt as a display heading with its one serif accent word. */
@Composable
fun PromptHeading(kind: app.jar.note.JarKind, modifier: Modifier = Modifier) {
    val (prompt, accent) = kind.prompt()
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

@Composable
private fun whoReads(state: JarState, me: String): String {
    val date = openingDay(state.now)
    return when (state.jar.visibility) {
        Visibility.Private -> stringResource(Res.string.who_reads_private)
        Visibility.Circle -> stringResource(Res.string.who_reads_circle, date)
        Visibility.Duo -> stringResource(Res.string.who_reads_duo, state.readers.firstOrNull { it.userId != me }?.displayName ?: stringResource(Res.string.who_friend), date)
    }
}

@Composable
private fun statsLine(s: JarSummary): String {
    val notes = if (s.myNotes == 1) stringResource(Res.string.stat_notes_one) else stringResource(Res.string.stat_notes, s.myNotes)
    val weeks = if (s.myWeeks == 1) stringResource(Res.string.stat_weeks_one) else stringResource(Res.string.stat_weeks, s.myWeeks)
    return stringResource(Res.string.stats_line, notes, weeks)
}
