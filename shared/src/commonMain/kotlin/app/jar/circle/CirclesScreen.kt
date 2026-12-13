package app.jar.circle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.account.Msg
import app.jar.jar.Jar
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CalmShapes
import app.jar.ui.components.GlassButton
import app.jar.ui.components.JarField
import app.jar.ui.components.SectionLabel
import app.jar.ui.components.TextAction
import app.jar.ui.label
import app.jar.ui.openingDate
import app.jar.ui.text
import app.jar.ui.theme.CardShape
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** Home: your circles, the duo jars that belong to none, and the ways to start or join one. [partners] maps a duo jar id to the friend's name. */
@Composable
fun CirclesScreen(
    model: CirclesModel,
    partners: Map<String, String>,
    now: Instant,
    prefillCode: String?,
    onOpenCircle: (Circle) -> Unit,
    onOpenJar: (String) -> Unit,
    onStartDuo: () -> Unit,
    onTryDuoCode: (String) -> Unit,
    onProfile: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    CirclesContent(state, partners, now, prefillCode, model::create, model::join, onOpenCircle, onOpenJar, onStartDuo, onTryDuoCode, onProfile)
}

@Composable
fun CirclesContent(
    state: CirclesState,
    partners: Map<String, String>,
    now: Instant,
    prefillCode: String?,
    onCreate: (String) -> Unit,
    onJoin: (String) -> Unit,
    onOpenCircle: (Circle) -> Unit,
    onOpenJar: (String) -> Unit,
    onStartDuo: () -> Unit,
    onTryDuoCode: (String) -> Unit,
    onProfile: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var code by remember(prefillCode) { mutableStateOf(prefillCode.orEmpty()) }
    Backdrop({ CalmShapes() }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextAction(stringResource(Res.string.circles_profile), onProfile) }
            AccentHeading(stringResource(Res.string.circles_title_prefix), stringResource(Res.string.circles_title_accent))
            if (state.offline) Text(stringResource(Res.string.offline_last_seen), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
            if (state.circles.isEmpty()) Text(stringResource(Res.string.circles_empty), style = Theme.type.body.copy(color = Theme.colors.inkMuted))
            state.circles.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().defaultMinSize(minHeight = JarDims.touch).glass(CardShape).clickable(role = Role.Button) { onOpenCircle(c) }.padding(JarDims.panePad),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text(c.name, style = Theme.type.title) }
            }

            SectionLabel(stringResource(Res.string.duo_section))
            state.duos.forEach { j -> DuoRow(j, partners[j.id], openingDate(now)) { onOpenJar(j.id) } }
            TextAction(stringResource(Res.string.duo_start), onStartDuo)

            state.error?.let {
                Text(it.text(), style = Theme.type.body)
                if (it.msg == Msg.NO_CIRCLE_WITH_CODE && code.isNotBlank()) TextAction(stringResource(Res.string.circles_try_duo), { onTryDuoCode(code) })
            }

            Column(Modifier.fillMaxWidth().glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                SectionLabel(stringResource(Res.string.circles_join_label))
                JarField(code, { code = it }, stringResource(Res.string.circles_code_label))
                GlassButton(stringResource(Res.string.circles_join), { onJoin(code) }, enabled = code.isNotBlank() && !state.joining)
            }
            Column(Modifier.fillMaxWidth().glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                SectionLabel(stringResource(Res.string.circles_start_label))
                JarField(name, { name = it }, stringResource(Res.string.circles_name_label))
                GlassButton(stringResource(Res.string.circles_start), { onCreate(name); name = "" }, enabled = name.isNotBlank() && !state.joining)
            }
        }
    }
}

@Composable
private fun DuoRow(jar: Jar, partner: String?, date: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = JarDims.touch).glass(CardShape).clickable(role = Role.Button, onClick = onClick).padding(JarDims.panePad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (partner != null) stringResource(Res.string.duo_row_title, partner, jar.kind.label()) else stringResource(Res.string.duo_row_waiting, jar.kind.label()),
                style = Theme.type.title,
            )
            Text(stringResource(Res.string.duo_row_sub, date), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
        }
    }
}
