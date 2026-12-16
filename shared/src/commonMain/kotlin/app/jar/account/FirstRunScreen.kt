package app.jar.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.AvatarPicker
import app.jar.ui.components.Avatars
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.Face
import app.jar.ui.components.JarField
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Said
import app.jar.ui.text
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.back
import jar.shared.generated.resources.first_run_continue
import jar.shared.generated.resources.first_run_lead
import jar.shared.generated.resources.first_run_title_accent
import jar.shared.generated.resources.first_run_title_prefix
import jar.shared.generated.resources.profile_avatar_label
import jar.shared.generated.resources.profile_name_label
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/** Shown once, when the account has no name yet. [onSaved] tells the session gate to look again. */
@Composable
fun FirstRunScreen(model: ProfileModel, onSaved: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    FirstRunContent(state, onContinue = { name, avatar -> model.save(name, avatar, onSaved) })
}

@Composable
fun FirstRunContent(state: ProfileState, onContinue: (String, String) -> Unit) =
    CharacterForm("", Avatars.first(), stringResource(Res.string.first_run_continue), state, null, onContinue)

/** Who someone is here: their name and one of the twenty. Used once at the start, and again from the profile with [onBack]. */
@Composable
fun CharacterForm(startName: String, startAvatar: String, button: String, state: ProfileState, onBack: (() -> Unit)?, onSave: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(startName) }
    var avatar by rememberSaveable { mutableStateOf(startAvatar) }
    val muted = Jar.type.small.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Jar.colors.inkMuted)
    Backdrop {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = JarDims.screenPad).padding(top = JarDims.tight, bottom = JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            if (onBack != null) BackChevron(onBack, stringResource(Res.string.back))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                AccentHeading(stringResource(Res.string.first_run_title_prefix), stringResource(Res.string.first_run_title_accent), if (onBack == null) Modifier.padding(top = JarDims.gap) else Modifier)
                Row(horizontalArrangement = Arrangement.spacedBy(JarDims.gap), verticalAlignment = Alignment.CenterVertically) {
                    Face(avatar, name, size = 96.dp)
                    JarField(
                        name, { name = it.take(MAX_NAME) }, stringResource(Res.string.profile_name_label), Modifier.weight(1f), textStyle = Jar.type.body.copy(fontSize = 19.sp, fontWeight = FontWeight.Medium),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    )
                }
                Text(stringResource(Res.string.first_run_lead), style = Jar.type.small.copy(color = Jar.colors.inkMuted))
                Text(stringResource(Res.string.profile_avatar_label), Modifier.semantics { heading() }, style = muted)
                AvatarPicker(avatar, { avatar = it })
            }
            state.error?.let { Said(it.text()) }
            PrimaryButton(button, { onSave(name, avatar) }, enabled = name.isNotBlank() && !state.saving)
        }
    }
}

internal const val MAX_NAME = 40
