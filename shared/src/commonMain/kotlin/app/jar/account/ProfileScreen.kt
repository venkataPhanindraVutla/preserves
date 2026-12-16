package app.jar.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.jar.circle.Circle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.AvatarPicker
import app.jar.ui.components.Avatars
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CornerSun
import app.jar.ui.components.GlassButton
import app.jar.ui.components.JarField
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.TextAction
import app.jar.ui.text
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** The word the user types to confirm deleting the account. Not translated: it is the same on every device. */
const val DELETE_WORD = "DELETE"

@Composable
fun ProfileScreen(model: ProfileModel, onBack: () -> Unit, circles: List<Circle> = emptyList(), muted: Set<String> = emptySet(), onMute: (String, Boolean) -> Unit = { _, _ -> }) {
    val state by model.state.collectAsStateWithLifecycle()
    ProfileContent(state, onSave = { n, a -> model.save(n, a) }, onSignOut = model::signOut, onDelete = model::deleteAccount, onBack = onBack, circles = circles, muted = muted, onMute = onMute)
}

@Composable
fun ProfileContent(state: ProfileState, onSave: (String, String) -> Unit, onSignOut: () -> Unit, onDelete: () -> Unit, onBack: () -> Unit,
    circles: List<Circle> = emptyList(), muted: Set<String> = emptySet(), onMute: (String, Boolean) -> Unit = { _, _ -> },
) {
    val profile = state.profile
    var name by remember(profile) { mutableStateOf(profile?.displayName.orEmpty()) }
    var avatar by remember(profile) { mutableStateOf(profile?.avatar ?: Avatars.first()) }
    var confirming by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    val changed = profile == null || name.trim() != profile.displayName || avatar != profile.avatar
    val scroll = rememberScrollState()
    Backdrop({ CornerSun(scroll) }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            BackChevron(onBack, stringResource(Res.string.profile_back), Jar.colors.ink)
            Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                AccentHeading(stringResource(Res.string.profile_title_prefix), stringResource(Res.string.profile_title_accent), Modifier.padding(end = 40.dp))
                Column(Modifier.glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                    JarField(name, { name = it.take(MAX_NAME) }, stringResource(Res.string.profile_name_label))
                    Text(stringResource(Res.string.profile_avatar_label).uppercase(), style = Jar.type.label.copy(color = Jar.colors.inkMuted))
                    AvatarPicker(avatar, { avatar = it })
                    if (state.saved && !changed) Text(stringResource(Res.string.profile_saved), style = Jar.type.body.copy(color = Jar.colors.tealText))
                }
                if (circles.isNotEmpty()) Column(Modifier.glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                    Text(stringResource(Res.string.profile_reminders_title).uppercase(), style = Jar.type.label.copy(color = Jar.colors.inkMuted))
                    circles.forEach { c ->
                        val on = c.id !in muted
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = JarDims.touch).toggleable(on, role = Role.Switch) { onMute(c.id, !it) },
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(Res.string.profile_reminder_circle, c.name), style = Jar.type.body, modifier = Modifier.weight(1f))
                            Switch(on, null)
                        }
                    }
                }
                state.error?.let { Text(it.text(), style = Jar.type.body) }
                GlassButton(stringResource(Res.string.profile_sign_out), onSignOut)
                if (confirming) {
                    Column(Modifier.glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                        Text(stringResource(Res.string.delete_title), style = Jar.type.title)
                        Text(stringResource(Res.string.delete_body), style = Jar.type.body)
                        JarField(typed, { typed = it }, stringResource(Res.string.delete_type_label))
                        GlassButton(stringResource(Res.string.delete_confirm), onDelete, enabled = typed == DELETE_WORD)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextAction(stringResource(Res.string.delete_keep), { confirming = false; typed = "" })
                        }
                    }
                } else TextAction(stringResource(Res.string.profile_delete), { confirming = true }, muted = true)
            }
            PrimaryButton(stringResource(Res.string.profile_save), { onSave(name, avatar) }, enabled = changed && name.isNotBlank() && !state.saving)
        }
    }
}
