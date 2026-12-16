package app.jar.jar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.account.Msg
import app.jar.circle.CirclesModel
import app.jar.circle.CirclesState
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.Backdrop
import app.jar.ui.components.InviteLabel
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.SoftButton
import app.jar.ui.openingDate
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.paperCard
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.join_cta
import jar.shared.generated.resources.join_from_accent
import jar.shared.generated.resources.join_from_prefix
import jar.shared.generated.resources.join_generic_accent
import jar.shared.generated.resources.join_generic_prefix
import jar.shared.generated.resources.join_jar_description
import jar.shared.generated.resources.join_not_now
import jar.shared.generated.resources.join_step1
import jar.shared.generated.resources.join_step2
import jar.shared.generated.resources.join_step3
import kotlin.time.Instant
import org.jetbrains.compose.resources.stringResource

/** The duo invite card. Opens the jar once the join lands (or you were already in). */
@Composable
fun JoinDuoScreen(model: CirclesModel, invite: Invite.Duo, now: Instant, onJoined: (String) -> Unit, onNotNow: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var tried by remember { mutableStateOf(false) }
    val mine = state.duos.firstOrNull { it.code == invite.code }
    LaunchedEffect(tried, state.joining, mine?.id) { if (tried && !state.joining && mine != null) onJoined(mine.id) }
    JoinDuoContent(invite, if (tried) state else state.copy(error = null), now, onJoin = { tried = true; model.joinDuo(invite.code) }, onNotNow = onNotNow)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JoinDuoContent(invite: Invite.Duo, state: CirclesState, now: Instant, onJoin: () -> Unit, onNotNow: () -> Unit) {
    val full = state.error?.msg == Msg.JAR_FULL
    val from = invite.from
    Backdrop {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                InviteLabel()
                JarPicture(0, JarLook(), stringResource(Res.string.join_jar_description), Modifier.width(170.dp))
                if (from != null) AccentHeading(stringResource(Res.string.join_from_prefix, from), stringResource(Res.string.join_from_accent), align = TextAlign.Center)
                else AccentHeading(stringResource(Res.string.join_generic_prefix), stringResource(Res.string.join_generic_accent), align = TextAlign.Center)
                Column(Modifier.fillMaxWidth().paperCard(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(stringResource(Res.string.join_step1), stringResource(Res.string.join_step2), stringResource(Res.string.join_step3, openingDate())).forEachIndexed { i, t ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("${i + 1}", style = Theme.type.body.copy(color = Theme.colors.ink), modifier = Modifier.width(18.dp))
                            Text(t, style = Theme.type.body)
                        }
                    }
                }
                state.error?.let { Text(it.text(), style = Theme.type.title, textAlign = TextAlign.Center) }
            }
            if (!full) PrimaryButton(stringResource(Res.string.join_cta), onJoin, enabled = !state.joining)
            SoftButton(stringResource(Res.string.join_not_now), onNotNow)
        }
    }
}
