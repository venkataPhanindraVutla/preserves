package app.jar.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.AvatarPicker
import app.jar.ui.components.Avatars
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CornerSun
import app.jar.ui.components.JarField
import app.jar.ui.components.PrimaryButton
import app.jar.ui.text
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Shown once, when the account has no name yet. [onSaved] tells the session gate to look again. */
@Composable
fun FirstRunScreen(model: ProfileModel, onSaved: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    FirstRunContent(state, onContinue = { name, avatar -> model.save(name, avatar, onSaved) })
}

@Composable
fun FirstRunContent(state: ProfileState, onContinue: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var avatar by remember { mutableStateOf(Avatars.first()) }
    val scroll = rememberScrollState()
    Backdrop({ CornerSun(scroll) }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                AccentHeading(stringResource(Res.string.first_run_title_prefix), stringResource(Res.string.first_run_title_accent), Modifier.padding(top = JarDims.screenTop, end = 64.dp))
                Text(stringResource(Res.string.first_run_lead), style = Jar.type.body)
                Column(Modifier.glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                    JarField(name, { name = it.take(MAX_NAME) }, stringResource(Res.string.profile_name_label))
                    Text(stringResource(Res.string.profile_avatar_label).uppercase(), style = Jar.type.label.copy(color = Jar.colors.inkMuted))
                    AvatarPicker(avatar, { avatar = it })
                }
                state.error?.let { Text(it.text(), style = Jar.type.body) }
            }
            PrimaryButton(stringResource(Res.string.first_run_continue), { onContinue(name, avatar) }, enabled = name.isNotBlank() && !state.saving)
        }
    }
}

internal const val MAX_NAME = 40
