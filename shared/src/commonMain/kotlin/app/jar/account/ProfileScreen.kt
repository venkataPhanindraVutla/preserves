package app.jar.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.circle.Circle
import app.jar.ui.components.ActionChip
import app.jar.ui.components.Avatars
import app.jar.ui.components.Backdrop
import app.jar.ui.components.BottomBar
import app.jar.ui.components.BottomSheet
import app.jar.ui.components.Divider
import app.jar.ui.components.Face
import app.jar.ui.components.ICON_DELETE
import app.jar.ui.components.ICON_GROUPS
import app.jar.ui.components.ICON_INVITE
import app.jar.ui.components.ICON_LEAVE
import app.jar.ui.components.ICON_NEXT
import app.jar.ui.components.ICON_RENAME
import app.jar.ui.components.JarField
import app.jar.ui.components.PathIcon
import app.jar.ui.components.Said
import app.jar.ui.components.SoftButton
import app.jar.ui.components.Tab
import app.jar.ui.components.TextAction
import app.jar.ui.text
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.paperCard
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.delete_body
import jar.shared.generated.resources.delete_confirm
import jar.shared.generated.resources.delete_keep
import jar.shared.generated.resources.delete_title
import jar.shared.generated.resources.delete_type_label
import jar.shared.generated.resources.home_have_code
import jar.shared.generated.resources.profile_change
import jar.shared.generated.resources.profile_delete
import jar.shared.generated.resources.profile_groups
import jar.shared.generated.resources.profile_reminder_circle
import jar.shared.generated.resources.profile_reminders_title
import jar.shared.generated.resources.profile_save
import jar.shared.generated.resources.profile_sign_out
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/** The word the user types to confirm deleting the account. Not translated: it is the same on every device. */
const val DELETE_WORD = "DELETE"

@Composable
fun ProfileScreen(
    model: ProfileModel, onTab: (Tab) -> Unit, onGroups: () -> Unit, onHaveCode: () -> Unit,
    circles: List<Circle> = emptyList(), muted: Set<String> = emptySet(), onMute: (String, Boolean) -> Unit = { _, _ -> },
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> }, said: Notice? = null,
) {
    val state by model.state.collectAsStateWithLifecycle()
    ProfileContent(state, { n, a, done -> model.save(n, a, done) }, model::signOut, model::deleteAccount, onTab, onGroups, onHaveCode, circles, muted, onMute, backHandler, said)
}

/** [onSave] runs its last argument once the server has the new name or character. */
@Composable
fun ProfileContent(
    state: ProfileState, onSave: (String, String, () -> Unit) -> Unit, onSignOut: () -> Unit, onDelete: () -> Unit,
    onTab: (Tab) -> Unit = {}, onGroups: () -> Unit = {}, onHaveCode: () -> Unit = {},
    circles: List<Circle> = emptyList(), muted: Set<String> = emptySet(), onMute: (String, Boolean) -> Unit = { _, _ -> },
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    /** What became of something done in a group the person has left since. */
    said: Notice? = null,
) {
    val c = Jar.colors
    val profile = state.profile
    val name = profile?.displayName.orEmpty()
    var editing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    backHandler(editing || deleting) { editing = false; deleting = false }
    if (editing) return CharacterForm(name, profile?.avatar ?: Avatars.first(), stringResource(Res.string.profile_save), state, { editing = false }) { n, a -> onSave(n, a) { editing = false } }
    Backdrop {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = JarDims.listPad).padding(bottom = JarDims.tight).semantics { if (deleting) hideFromAccessibility() },
            verticalArrangement = Arrangement.spacedBy(JarDims.gap),
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = JarDims.screenPad), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Face(profile?.avatar.orEmpty(), name, size = 124.dp)
                    Text(name, Modifier.semantics { heading() }, style = Jar.type.display.copy(textAlign = TextAlign.Center))
                    ActionChip(stringResource(Res.string.profile_change), { editing = true }) { PathIcon(ICON_RENAME, it, 15.dp) }
                }
                Rows {
                    ActionRow(ICON_GROUPS, stringResource(Res.string.profile_groups), if (circles.isEmpty()) "" else circles.size.toString(), onGroups)
                    Divider()
                    ActionRow(ICON_INVITE, stringResource(Res.string.home_have_code), "", onHaveCode)
                }
                if (circles.isNotEmpty()) Rows {
                    Text(stringResource(Res.string.profile_reminders_title), Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() }, style = Jar.type.body.copy(fontWeight = FontWeight.SemiBold))
                    circles.forEach { circle ->
                        val on = circle.id !in muted
                        Divider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 54.dp).toggleable(on, role = Role.Switch) { onMute(circle.id, !it) },
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(Res.string.profile_reminder_circle, circle.name), Modifier.weight(1f), style = Jar.type.body)
                            Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent, uncheckedTrackColor = c.paper, uncheckedThumbColor = c.inkMuted, uncheckedBorderColor = c.inkMuted))
                        }
                    }
                }
                Rows {
                    ActionRow(ICON_LEAVE, stringResource(Res.string.profile_sign_out), null, onSignOut)
                    Divider()
                    ActionRow(ICON_DELETE, stringResource(Res.string.profile_delete), null, { deleting = true }, c.danger)
                }
                state.error?.let { Said(it.text()) }
            }
            said?.let { Said(it.text()) }
            BottomBar(Tab.Profile, onTab)
        }
        if (deleting) DeleteAccount(onDelete) { deleting = false }
    }
}

@Composable
private fun BoxScope.DeleteAccount(onDelete: () -> Unit, onClose: () -> Unit) = BottomSheet(onClose) {
    var typed by remember { mutableStateOf("") }
    Text(stringResource(Res.string.delete_title), style = Jar.type.title)
    Text(stringResource(Res.string.delete_body), style = Jar.type.body)
    JarField(typed, { typed = it }, stringResource(Res.string.delete_type_label))
    SoftButton(stringResource(Res.string.delete_confirm), onDelete, enabled = typed == DELETE_WORD)
    TextAction(stringResource(Res.string.delete_keep), onClose, Modifier.align(Alignment.CenterHorizontally))
}

@Composable
private fun Rows(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().paperCard().padding(horizontal = JarDims.gap), content = content)

/** One thing to do: an icon, what it is and, when it opens something ([value] is not null), a value and an arrow. */
@Composable
private fun ActionRow(icon: String, text: String, value: String?, onClick: () -> Unit, color: Color = Jar.colors.ink) = Row(
    Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(role = Role.Button, onClick = onClick),
    horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically,
) {
    PathIcon(icon, color, 20.dp)
    Text(text, Modifier.weight(1f), style = Jar.type.body.copy(fontSize = 17.sp, color = color))
    if (value != null) {
        Text(value, style = Jar.type.small.copy(color = Jar.colors.inkMuted))
        PathIcon(ICON_NEXT, Jar.colors.inkMuted, 16.dp)
    }
}
