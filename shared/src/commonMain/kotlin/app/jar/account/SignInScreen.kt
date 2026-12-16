package app.jar.account

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.jar.seal.Openings
import app.jar.ui.components.CornerSun
import kotlinx.datetime.toLocalDateTime
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CodeBoxes
import app.jar.ui.components.GlassButton
import app.jar.ui.components.GoogleMark
import app.jar.jar.JarArt
import app.jar.ui.components.JarField
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.TextAction
import app.jar.ui.components.WelcomeShapes
import app.jar.ui.text
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/** [googleIdToken] opens Google's sheet and returns (ID token, raw nonce), or null if the user backs out. Android supplies it. */
@Composable
fun SignInScreen(model: SignInModel, googleIdToken: suspend () -> Pair<String, String>?) {
    val scope = rememberCoroutineScope()
    val state by model.state.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    val resendAt = (state as? SignInState.CodeSent)?.resendAvailableAtMillis
    LaunchedEffect(resendAt) {
        now = Clock.System.now().toEpochMilliseconds()
        while (resendAt != null && now < resendAt) { delay(1_000); now = Clock.System.now().toEpochMilliseconds() }
    }
    SignInContent(
        state, now,
        onGoogle = {
            scope.launch {
                runCatching { googleIdToken() }
                    .onSuccess { token -> token?.let { (id, nonce) -> model.googleToken(id, nonce) } }
                    .onFailure { model.googleFailed() }
            }
        },
        onSendCode = model::sendCode, onVerify = model::verify, onResend = model::resend, onChangeEmail = model::changeEmail,
    )
}

@Composable
fun SignInContent(
    state: SignInState,
    nowMillis: Long,
    onGoogle: () -> Unit,
    onSendCode: (String) -> Unit,
    onVerify: (String) -> Unit,
    onResend: () -> Unit,
    onChangeEmail: () -> Unit,
) {
    when (state) {
        is SignInState.CodeSent -> {
            val scroll = rememberScrollState()
            Backdrop({ CornerSun(scroll) }) { CodeStep(state, nowMillis, scroll, onVerify, onResend, onChangeEmail) }
        }
        is SignInState.EnterEmail -> Backdrop({ }) { EmailStep(state, onGoogle, onSendCode) }
        SignInState.SignedIn -> Unit
    }
}

@Composable
private fun EmailStep(state: SignInState.EnterEmail, onGoogle: () -> Unit, onSendCode: (String) -> Unit) {
    var asking by remember { mutableStateOf(state.error != null) }
    var email by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            // The shapes belong to the picture: the words start below them and they move together.
            Box(Modifier.fillMaxWidth().padding(top = JarDims.screenTop), contentAlignment = Alignment.Center) {
                WelcomeShapes()
                JarArt(level = 0.12f, tag = stringResource(Res.string.jar_tag, Openings.start.toLocalDateTime(Openings.zone).year), description = stringResource(Res.string.app_title), modifier = Modifier.width(JarDims.heroJar))
            }
            Text(stringResource(Res.string.app_title), style = Jar.type.hero)
            Text(stringResource(Res.string.signin_tagline), style = Jar.type.lead)
        }
        if (asking) {
            Column(Modifier.glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                JarField(
                    email, { email = it }, stringResource(Res.string.signin_email_label),
                    error = state.error?.text(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSendCode(email) }),
                )
            }
        }
        PrimaryButton(stringResource(Res.string.signin_google), onGoogle, icon = { GoogleMark(it) })
        GlassButton(
            stringResource(if (asking) Res.string.signin_email_send else Res.string.signin_email_cta),
            { if (asking) onSendCode(email) else asking = true },
            enabled = !state.sending,
        )
        Text(stringResource(Res.string.signin_no_passwords), style = Jar.type.small, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun CodeStep(state: SignInState.CodeSent, nowMillis: Long, scroll: ScrollState, onVerify: (String) -> Unit, onResend: () -> Unit, onChangeEmail: () -> Unit) {
    var code by remember(state.email) { mutableStateOf("") }
    // A failed try clears the boxes so the user can type again; the email stays.
    LaunchedEffect(state.error) { if (state.error != null) code = "" }
    val wait = ((state.resendAvailableAtMillis - nowMillis + 999) / 1000).coerceAtLeast(0)
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
        Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            AccentHeading(stringResource(Res.string.code_title_prefix), stringResource(Res.string.code_title_accent), Modifier.padding(top = JarDims.screenTop, end = 64.dp))
            Text(stringResource(Res.string.code_sent_to, state.email), style = Jar.type.body)
            Column(Modifier.glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                CodeBoxes(code, { code = it; if (it.length == CODE_LENGTH) onVerify(it) }, stringResource(Res.string.code_boxes_description), error = state.error != null, onDone = { onVerify(code) })
                state.error?.let { Text(it.text(), style = Jar.type.body) }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TextAction(
                    if (wait > 0) stringResource(Res.string.code_resend_in, "${wait / 60}:${(wait % 60).toString().padStart(2, '0')}") else stringResource(Res.string.code_resend),
                    onResend, enabled = wait == 0L,
                )
                TextAction(stringResource(Res.string.code_change_email), onChangeEmail, muted = true)
            }
        }
        PrimaryButton(stringResource(Res.string.code_verify), { onVerify(code) }, enabled = code.length == CODE_LENGTH && !state.verifying)
    }
}
