package app.jar.jar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import app.jar.note.EditableNote
import app.jar.note.NoteDraft
import app.jar.ui.components.SectionLabel
import app.jar.ui.theme.CardShape
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration
import kotlin.time.Instant

@Composable
private fun Duration.sealing(): String =
    if (inWholeHours > 0) stringResource(Res.string.note_sealing_hours, inWholeHours.toInt())
    else stringResource(Res.string.note_sealing_min, inWholeMinutes.toInt().coerceAtLeast(1))

/**
 * The author's own notes still inside their 24 hours, with the time left. Tap to edit, swipe (or the "Delete note" action) to delete.
 * Only the time is shown: a note's words are never drawn on this screen.
 */
@Composable
fun EditableNotes(
    notes: List<EditableNote>, now: Instant, onEdit: (EditableNote) -> Unit, onDelete: (EditableNote) -> Unit, modifier: Modifier = Modifier,
    drafts: List<NoteDraft> = emptyList(), onEditDraft: (NoteDraft) -> Unit = {},
) {
    val open = notes.filter { it.sealsAt > now }
    if (open.isEmpty() && drafts.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
        SectionLabel(stringResource(Res.string.editable_title))
        drafts.forEach { d ->
            key(d.id) {
                Column(
                    Modifier.fillMaxWidth().glass(CardShape, lift = false).defaultMinSize(minHeight = JarDims.touch)
                        .clickable(role = Role.Button) { onEditDraft(d) }.semantics(mergeDescendants = true) {}.padding(JarDims.panePad),
                ) {
                    Text(stringResource(Res.string.draft_waiting), style = Theme.type.title)
                    Text(stringResource(Res.string.draft_edit_hint), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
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
                        Box(Modifier.fillMaxWidth().background(Theme.colors.terracotta, CardShape).padding(horizontal = JarDims.gap), contentAlignment = Alignment.CenterEnd) {
                            Text(delete, style = Theme.type.body.copy(color = Theme.colors.ink))
                        }
                    },
                    enableDismissFromStartToEnd = false,
                ) {
                    Column(
                        Modifier.fillMaxWidth().glass(CardShape, lift = false).defaultMinSize(minHeight = JarDims.touch)
                            .clickable(role = Role.Button) { onEdit(n) }
                            .semantics(mergeDescendants = true) { customActions = listOf(CustomAccessibilityAction(delete) { onDelete(n); true }) }
                            .padding(JarDims.panePad),
                    ) {
                        Text(left, style = Theme.type.title)
                        Text(stringResource(Res.string.note_edit_hint), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
                    }
                }
            }
        }
    }
}
