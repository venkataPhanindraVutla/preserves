package app.jar.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.account.Msg
import app.jar.circle.Circle
import app.jar.circle.CirclesModel
import app.jar.circle.MIN_NAME
import app.jar.jar.RenameField
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.ActionChip
import app.jar.ui.components.BottomSheet
import app.jar.ui.components.ICON_CLOSE
import app.jar.ui.components.ICON_NEXT
import app.jar.ui.components.IconTap
import app.jar.ui.components.JarField
import app.jar.ui.components.LoadFailed
import app.jar.ui.components.PathIcon
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.TextAction
import app.jar.ui.components.loading
import app.jar.ui.components.skeleton
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.paperCard
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.circles_code_label
import jar.shared.generated.resources.circles_join
import jar.shared.generated.resources.circles_name_label
import jar.shared.generated.resources.circles_start
import jar.shared.generated.resources.circles_try_duo
import jar.shared.generated.resources.jar_who_join
import jar.shared.generated.resources.jar_who_only_you
import jar.shared.generated.resources.jar_who_people
import jar.shared.generated.resources.offline_last_seen
import jar.shared.generated.resources.sheet_circle_jars
import jar.shared.generated.resources.sheet_circle_jars_none
import jar.shared.generated.resources.sheet_circle_jars_one
import jar.shared.generated.resources.sheet_circles_accent
import jar.shared.generated.resources.sheet_circles_close
import jar.shared.generated.resources.sheet_circles_empty
import jar.shared.generated.resources.sheet_circles_loading
import jar.shared.generated.resources.sheet_circles_prefix
import jar.shared.generated.resources.sheet_join
import jar.shared.generated.resources.sheet_start
import org.jetbrains.compose.resources.stringResource

private enum class Mode { None, Start, Join }

/**
 * Your groups, as a sheet over Home or the profile: one row each, opening the group's own screen, where everything about it is done.
 * [prefillCode] non-null opens the join field (empty for "I have an invite", the code from a link otherwise): nothing
 * joins until the user taps Join. [jarCounts] maps a circle id to its jars.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CirclesSheet(
    model: CirclesModel,
    jarCounts: Map<String, Int>,
    prefillCode: String?,
    onOpen: (Circle) -> Unit,
    onTryDuoCode: (String) -> Unit,
    onClose: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var mode by remember(prefillCode) { mutableStateOf(if (prefillCode != null) Mode.Join else Mode.None) }
    var code by remember(prefillCode) { mutableStateOf(prefillCode.orEmpty()) }
    var name by remember { mutableStateOf("") }
    val idle = !state.offline && !state.joining
    val muted = Theme.type.body.copy(color = Theme.colors.inkMuted)
    Box(Modifier.fillMaxSize()) {
        BottomSheet(onClose) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AccentHeading(stringResource(Res.string.sheet_circles_prefix), stringResource(Res.string.sheet_circles_accent), Modifier.weight(1f), size = 28.sp)
                IconTap(ICON_CLOSE, stringResource(Res.string.sheet_circles_close), onClose)
            }
            if (state.offline) Text(stringResource(Res.string.offline_last_seen), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
            when {
                state.circles.isNotEmpty() -> state.circles.forEach { GroupRow(it.name, state.people[it.id], jarCounts[it.id] ?: 0) { onOpen(it) } }
                state.loaded -> Text(stringResource(Res.string.sheet_circles_empty), style = muted)
                state.joining -> Column(Modifier.loading(stringResource(Res.string.sheet_circles_loading)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(2) {
                        Column(Modifier.fillMaxWidth().height(60.dp).paperCard().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                            Box(Modifier.fillMaxWidth(0.5f).height(14.dp).skeleton())
                            Box(Modifier.fillMaxWidth(0.35f).height(11.dp).skeleton())
                        }
                    }
                }
                else -> state.error?.let { LoadFailed(it.text(), { model.refresh() }) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip(stringResource(Res.string.sheet_start), { mode = Mode.Start }, filled = mode == Mode.Start)
                ActionChip(stringResource(Res.string.sheet_join), { mode = Mode.Join }, filled = mode == Mode.Join)
            }
            when (mode) {
                Mode.Start -> {
                    RenameField(name, { name = it }, stringResource(Res.string.circles_name_label))
                    PrimaryButton(stringResource(Res.string.circles_start), { model.create(name) { name = ""; mode = Mode.None } }, enabled = name.trim().length >= MIN_NAME && idle)
                }
                Mode.Join -> {
                    JarField(code, { code = it }, stringResource(Res.string.circles_code_label))
                    PrimaryButton(stringResource(Res.string.circles_join), { model.join(code) }, enabled = code.isNotBlank() && idle)
                }
                Mode.None -> Unit
            }
            // Before the groups have loaded the error is already in their place.
            state.error?.takeIf { state.loaded }?.let {
                Text(it.text(), style = Theme.type.body)
                if (it.msg == Msg.NO_CIRCLE_WITH_CODE && code.isNotBlank()) TextAction(stringResource(Res.string.circles_try_duo), { onTryDuoCode(code) })
            }
        }
    }
}

/** A group's name over "5 people · 3 jars"; [people] is null until they are counted. */
@Composable
private fun GroupRow(name: String, people: Int?, jars: Int, onOpen: () -> Unit) {
    val jarsText = when (jars) {
        0 -> stringResource(Res.string.sheet_circle_jars_none)
        1 -> stringResource(Res.string.sheet_circle_jars_one)
        else -> stringResource(Res.string.sheet_circle_jars, jars)
    }
    val peopleText = when {
        people == null || people == 0 -> null
        people == 1 -> stringResource(Res.string.jar_who_only_you)
        else -> stringResource(Res.string.jar_who_people, people)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).paperCard().clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = Theme.type.body.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold))
            Text(if (peopleText == null) jarsText.replaceFirstChar { it.uppercase() } else stringResource(Res.string.jar_who_join, peopleText, jarsText), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
        }
        PathIcon(ICON_NEXT, Theme.colors.inkMuted, 18.dp)
    }
}
