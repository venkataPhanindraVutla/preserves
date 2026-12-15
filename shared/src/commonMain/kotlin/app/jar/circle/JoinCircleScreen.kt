package app.jar.circle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import app.jar.jar.Invite
import app.jar.jar.JarArt
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CalmShapes
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.SectionLabel
import app.jar.ui.components.TextAction
import app.jar.ui.openingDate
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.glass
import app.jar.seal.Openings
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** The circle invite card. Lands on Home (via [onJoined]) once the join works or you were already in. */
@Composable
fun JoinCircleScreen(model: CirclesModel, invite: Invite.Circle, now: Instant, onJoined: () -> Unit, onNotNow: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var tried by remember { mutableStateOf(false) }
    val mine = state.circles.any { it.code == invite.code }
    LaunchedEffect(tried, state.joining, mine) { if (tried && !state.joining && mine) onJoined() }
    JoinCircleContent(invite, if (tried) state else state.copy(error = null), now, onJoin = { tried = true; model.join(invite.code) }, onNotNow = onNotNow)
}

@Composable
fun JoinCircleContent(invite: Invite.Circle, state: CirclesState, now: Instant, onJoin: () -> Unit, onNotNow: () -> Unit) {
    val name = invite.name ?: stringResource(Res.string.join_circle_unnamed)
    Backdrop({ CalmShapes() }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                SectionLabel(stringResource(Res.string.join_header))
                JarArt(0.08f, "", stringResource(Res.string.join_circle_jar_description), Modifier.width(110.dp))
                AccentHeading(
                    if (invite.from != null) stringResource(Res.string.join_circle_from_prefix, invite.from) else stringResource(Res.string.join_circle_generic_prefix),
                    name,
                )
                Column(Modifier.fillMaxWidth().glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(Res.string.join_circle_kind).uppercase(), style = Theme.type.label)
                    listOf(
                        stringResource(Res.string.join_circle_step1), stringResource(Res.string.join_circle_step2),
                        stringResource(Res.string.join_circle_step3, openingDate(maxOf(now, Openings.start))),
                    ).forEachIndexed { i, t ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("${i + 1}", style = Theme.type.body.copy(color = Theme.colors.ink), modifier = Modifier.width(18.dp))
                            Text(t, style = Theme.type.body)
                        }
                    }
                }
                state.error?.let { Text(it.text(), style = Theme.type.title, textAlign = TextAlign.Center) }
            }
            PrimaryButton(stringResource(Res.string.join_circle_cta), onJoin, enabled = !state.joining)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextAction(stringResource(Res.string.join_not_now), onNotNow) }
        }
    }
}
