package app.jar.jar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.jar.note.DropResult
import app.jar.note.EditableNote
import app.jar.note.NoteDraft
import app.jar.ui.components.ActionChip
import app.jar.ui.components.BottomSheet
import app.jar.ui.components.GroupLabel
import app.jar.ui.components.SoftButton
import app.jar.ui.components.TextAction
import app.jar.ui.label
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.LightColors
import app.jar.ui.theme.RowShape
import app.jar.ui.theme.paperCard
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.draft_waiting
import jar.shared.generated.resources.editable_title
import jar.shared.generated.resources.jar_cancel
import jar.shared.generated.resources.note_delete
import jar.shared.generated.resources.note_delete_short
import jar.shared.generated.resources.note_edit
import jar.shared.generated.resources.note_edit_desc
import jar.shared.generated.resources.note_row_photo
import jar.shared.generated.resources.note_row_voice
import jar.shared.generated.resources.note_sealing_hours
import jar.shared.generated.resources.note_sealing_min
import jar.shared.generated.resources.refused_copy
import jar.shared.generated.resources.refused_delete_body
import jar.shared.generated.resources.refused_delete_title
import jar.shared.generated.resources.refused_invalid
import jar.shared.generated.resources.refused_jar
import jar.shared.generated.resources.refused_not_member
import jar.shared.generated.resources.refused_title
import kotlin.time.Duration
import kotlin.time.Instant
import org.jetbrains.compose.resources.stringResource

@Composable
private fun Duration.sealing(): String =
    if (inWholeHours > 0) stringResource(Res.string.note_sealing_hours, inWholeHours.toInt())
    else stringResource(Res.string.note_sealing_min, inWholeMinutes.toInt().coerceAtLeast(1))

/** Which note it is, for its author: its first words on one line, or what it holds when there are none. */
@Composable
private fun firstWords(body: String?, link: String?, place: String?, photo: Boolean): String =
    listOf(body, link?.substringAfter("://"), place).firstOrNull { !it.isNullOrBlank() }?.trim()?.replace(Regex("\\s+"), " ")
        ?: stringResource(if (photo) Res.string.note_row_photo else Res.string.note_row_voice)

@Composable
private fun NoteDraft.firstWords() = firstWords(body, linkUrl, placeName, photoFile != null)

/**
 * The author's own notes still inside their 24 hours: which one it is, with the time left. Swiping one away deletes it too.
 * Only these are ever drawn on this screen: a sealed note's words are not.
 */
@Composable
fun EditableNotes(
    notes: List<EditableNote>, now: Instant, onEdit: (EditableNote) -> Unit, onDelete: (EditableNote) -> Unit, modifier: Modifier = Modifier,
    drafts: List<NoteDraft> = emptyList(), onEditDraft: (NoteDraft) -> Unit = {},
) {
    val open = notes.filter { it.sealsAt > now }
    if (open.isEmpty() && drafts.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
        GroupLabel(stringResource(Res.string.editable_title))
        drafts.forEach { d ->
            key(d.id) {
                Column(
                    Modifier.fillMaxWidth().paperCard().defaultMinSize(minHeight = JarDims.touch)
                        .clickable(role = Role.Button) { onEditDraft(d) }.semantics(mergeDescendants = true) {}.padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(d.firstWords(), style = Theme.type.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(Res.string.draft_waiting), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
                }
            }
        }
        open.forEach { n ->
            key(n.id) {
                val left = (n.sealsAt - now).sealing()
                val delete = stringResource(Res.string.note_delete)
                val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { if (it == SwipeToDismissBoxValue.EndToStart) { onDelete(n); true } else false })
                SwipeToDismissBox(
                    swipe,
                    backgroundContent = {
                        // Only while it is being swiped: at rest its colour would show at the row's corners.
                        if (swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart) Box(Modifier.fillMaxSize().background(Theme.colors.rose, RowShape).padding(horizontal = JarDims.gap), contentAlignment = Alignment.CenterEnd) {
                            Text(delete, style = Theme.type.body.copy(color = LightColors.ink))
                        }
                    },
                    enableDismissFromStartToEnd = false,
                ) {
                    NoteRow(firstWords(n.body, n.linkUrl, n.placeName, n.photoPath != null), left) {
                        ActionChip(stringResource(Res.string.note_edit), { onEdit(n) }, description = stringResource(Res.string.note_edit_desc))
                        ActionChip(stringResource(Res.string.note_delete_short), { onDelete(n) }, description = delete, color = Theme.colors.danger)
                    }
                }
            }
        }
    }
}

/** A note's first [words] on one line and what there is to know [about] it, which comes first on Home; its small controls are below when large text leaves no room beside them. */
@Composable
private fun NoteRow(words: String, about: String, aboutFirst: Boolean = false, controls: @Composable () -> Unit) {
    val texts = @Composable { modifier: Modifier ->
        Column(modifier.padding(end = 8.dp, top = 4.dp, bottom = 4.dp)) {
            val first = Theme.type.body.copy(fontWeight = FontWeight.SemiBold)
            val second = Theme.type.small.copy(color = Theme.colors.inkMuted)
            if (aboutFirst) Text(about, style = first)
            Text(words, style = if (aboutFirst) second else first, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!aboutFirst) Text(about, style = second)
        }
    }
    val card = Modifier.fillMaxWidth().paperCard().padding(start = 14.dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
    val chips = @Composable { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { controls() } }
    if (LocalDensity.current.fontScale > 1.2f) Column(card) { texts(Modifier); chips() }
    else Row(card, verticalAlignment = Alignment.CenterVertically) { texts(Modifier.weight(1f)); chips() }
}

/** Keeps a refused note's words, or lets them go. */
@Composable
private fun RefusedControls(d: NoteDraft, onCopy: (String) -> Unit, onDelete: (NoteDraft) -> Unit) {
    val words = listOfNotNull(d.body.ifBlank { null }, d.linkUrl, d.placeName).joinToString("\n")
    if (words.isNotEmpty()) ActionChip(stringResource(Res.string.refused_copy), { onCopy(words) })
    ActionChip(stringResource(Res.string.note_delete_short), { onDelete(d) }, description = stringResource(Res.string.note_delete), color = Theme.colors.danger)
}

/** On Home: a note the server would not take, whose jar is not there to show it any more. */
@Composable
fun RefusedOnHome(d: NoteDraft, onCopy: (String) -> Unit, onDelete: (NoteDraft) -> Unit) =
    NoteRow(d.firstWords(), stringResource(Res.string.refused_jar, d.jarName ?: d.kind.label()), aboutFirst = true) { RefusedControls(d, onCopy, onDelete) }

/** Notes the server would not take: which, why, and a way to keep the words or let them go. */
@Composable
fun RefusedNotes(notes: List<NoteDraft>, onCopy: (String) -> Unit, onDelete: (NoteDraft) -> Unit) {
    if (notes.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
        GroupLabel(stringResource(Res.string.refused_title))
        notes.forEach { d ->
            NoteRow(d.firstWords(), stringResource(if (d.failed == DropResult.NotMember) Res.string.refused_not_member else Res.string.refused_invalid)) { RefusedControls(d, onCopy, onDelete) }
        }
    }
}

/** Asks first: no server has this note, so there is nothing to bring back. */
@Composable
fun BoxScope.DeleteRefused(onDelete: () -> Unit, onClose: () -> Unit) = BottomSheet(onClose) {
    Text(stringResource(Res.string.refused_delete_title), style = Theme.type.title)
    Text(stringResource(Res.string.refused_delete_body), style = Theme.type.body)
    SoftButton(stringResource(Res.string.note_delete), onDelete)
    TextAction(stringResource(Res.string.jar_cancel), onClose, Modifier.align(Alignment.CenterHorizontally))
}
