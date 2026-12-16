package app.jar.account

import androidx.compose.foundation.layout.width
import app.jar.jar.JarPicture
import app.jar.jar.JarLook
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CodeBoxes
import app.jar.ui.components.GoogleMark
import app.jar.ui.components.JarField
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.SoftButton
import app.jar.ui.components.TextAction
import app.jar.ui.text
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.app_title
import jar.shared.generated.resources.back
import jar.shared.generated.resources.code_boxes_description
import jar.shared.generated.resources.code_change_email
import jar.shared.generated.resources.code_resend
import jar.shared.generated.resources.code_resend_in
import jar.shared.generated.resources.code_sent_to
import jar.shared.generated.resources.code_title_accent
import jar.shared.generated.resources.code_title_prefix
import jar.shared.generated.resources.code_verify
import jar.shared.generated.resources.home_have_code
import jar.shared.generated.resources.signin_email_cta
import jar.shared.generated.resources.signin_email_label
import jar.shared.generated.resources.signin_email_send
import jar.shared.generated.resources.signin_google
import jar.shared.generated.resources.signin_invite_first
import jar.shared.generated.resources.signin_tagline
import jar.shared.generated.resources.signin_title
import jar.shared.generated.resources.welcome
import jar.shared.generated.resources.welcome_accent
import jar.shared.generated.resources.welcome_art
import jar.shared.generated.resources.welcome_begin
import jar.shared.generated.resources.welcome_prefix
import jar.shared.generated.resources.welcome_signin
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** [googleIdToken] opens Google's sheet and returns (ID token, raw nonce), or null if the user backs out. Android supplies it. */
@Composable
fun SignInScreen(model: SignInModel, googleIdToken: suspend () -> Pair<String, String>?, onHaveInvite: (Boolean) -> Unit = {}, backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> }) {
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
        onSendCode = model::sendCode, onVerify = model::verify, onResend = model::resend, onChangeEmail = model::changeEmail, onHaveInvite = onHaveInvite, backHandler = backHandler,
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
    /** They have a code to add once they are in, or not after all. */
    onHaveInvite: (Boolean) -> Unit = {},
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
) {
    // What the welcome screen was left with; null while it is still there.
    var invited by rememberSaveable { mutableStateOf<Boolean?>(null) }
    when (state) {
        is SignInState.CodeSent -> Backdrop { CodeStep(state, nowMillis, onVerify, onResend, onChangeEmail) }
        is SignInState.EnterEmail -> Backdrop {
            // An error is about signing in, so it is shown there.
            if (invited == null && state.error == null) Welcome { invited = it; onHaveInvite(it) }
            else {
                backHandler(true) { invited = null }
                EmailStep(state, invited == true, { invited = null }, onGoogle, onSendCode)
            }
        }
        SignInState.SignedIn -> Unit
    }
}

/** The picture first, then what the app is for and the way in. [onBegin] gets whether they have an invite. */
@Composable
private fun Welcome(onBegin: (invited: Boolean) -> Unit) {
    val c = Jar.colors
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = JarDims.gap), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val art = minOf(maxWidth * 1.14f, maxHeight * 0.66f)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(painterResource(Res.drawable.welcome), stringResource(Res.string.welcome_art), Modifier.requiredSize(art).melted(), contentScale = ContentScale.Fit)
                Text(stringResource(Res.string.app_title).lowercase(), style = Jar.type.display.copy(fontSize = 30.sp, lineHeight = 32.sp, color = c.accent))
                AccentHeading(stringResource(Res.string.welcome_prefix), stringResource(Res.string.welcome_accent), Modifier.padding(horizontal = JarDims.screenPad), size = Jar.type.hero.fontSize, align = TextAlign.Center)
                Text(stringResource(Res.string.signin_tagline), Modifier.padding(horizontal = JarDims.screenPad), style = Jar.type.body.copy(fontSize = 17.sp, color = c.inkMuted, textAlign = TextAlign.Center))
            }
        }
        Column(Modifier.padding(horizontal = JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PrimaryButton(stringResource(Res.string.welcome_begin), { onBegin(false) })
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)) {
                TextAction(stringResource(Res.string.welcome_signin), { onBegin(false) })
                TextAction(stringResource(Res.string.home_have_code), { onBegin(true) })
            }
        }
    }
}

/** Enough memories for a jar that looks lived in. */
private const val SOME = 12

/** Fades a picture's edges into the page. */
private fun Modifier.melted() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.09f to Color.Black, 0.66f to Color.Black, 0.98f to Color.Transparent), blendMode = BlendMode.DstIn)
    drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.09f to Color.Black, 0.91f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

@Composable
private fun EmailStep(state: SignInState.EnterEmail, invited: Boolean, onBack: () -> Unit, onGoogle: () -> Unit, onSendCode: (String) -> Unit) {
    var asking by remember { mutableStateOf(state.error != null) }
    var email by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = JarDims.screenPad).padding(top = JarDims.tight, bottom = JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
        BackChevron(onBack, stringResource(Res.string.back))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            Text(stringResource(Res.string.signin_title), Modifier.semantics { heading() }, style = Jar.type.display)
            if (invited) Text(stringResource(Res.string.signin_invite_first), style = Jar.type.body.copy(color = Jar.colors.inkMuted))
            if (!asking) JarPicture(SOME, JarLook(), "", Modifier.align(Alignment.CenterHorizontally).padding(top = JarDims.screenPad).width(200.dp))
            if (asking) JarField(
                email, { email = it }, stringResource(Res.string.signin_email_label),
                error = state.error?.text(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSendCode(email) }),
            )
        }
        PrimaryButton(stringResource(Res.string.signin_google), onGoogle, icon = { GoogleMark(it) })
        SoftButton(
            stringResource(if (asking) Res.string.signin_email_send else Res.string.signin_email_cta),
            { if (asking) onSendCode(email) else asking = true },
            enabled = !state.sending,
        )
    }
}

@Composable
private fun CodeStep(state: SignInState.CodeSent, nowMillis: Long, onVerify: (String) -> Unit, onResend: () -> Unit, onChangeEmail: () -> Unit) {
    var code by remember(state.email) { mutableStateOf("") }
    // A failed try clears the boxes so the user can type again; the email stays.
    LaunchedEffect(state.error) { if (state.error != null) code = "" }
    val wait = ((state.resendAvailableAtMillis - nowMillis + 999) / 1000).coerceAtLeast(0)
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            AccentHeading(stringResource(Res.string.code_title_prefix), stringResource(Res.string.code_title_accent), Modifier.padding(top = JarDims.screenTop))
            Text(stringResource(Res.string.code_sent_to, state.email), style = Jar.type.body)
            Column(verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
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
