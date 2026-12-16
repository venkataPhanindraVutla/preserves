package app.jar.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.jar.R
import app.jar.ui.components.TextAction
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.lifted
import app.jar.ui.theme.paperCard
import app.jar.update.UpdateState

/** A paper strip for the update's steps; "Not now" hides it until the app restarts. */
@Composable
fun UpdateBanner(state: UpdateState, onUpdate: () -> Unit, onContinue: () -> Unit, onOpenSite: () -> Unit, modifier: Modifier = Modifier) {
    var dismissed by remember { mutableStateOf(false) }
    if (dismissed || state is UpdateState.Idle) return
    Row(
        modifier.fillMaxWidth().lifted(PaneShape).paperCard(PaneShape).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val line = when (state) {
            is UpdateState.Ready -> stringResource(R.string.update_ready, state.release.versionName)
            is UpdateState.NeedsPermission -> stringResource(R.string.update_permission)
            is UpdateState.Downloading -> stringResource(R.string.update_downloading, state.percent)
            is UpdateState.Installing -> stringResource(R.string.update_installing)
            is UpdateState.Failed -> stringResource(R.string.update_failed)
            UpdateState.Idle -> ""
        }
        val failed = state is UpdateState.Failed
        Text(
            line, style = Jar.type.body,
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = JarDims.touch).padding(vertical = 12.dp)
                .then(if (failed) Modifier.clickable(role = Role.Button, onClick = onOpenSite) else Modifier),
        )
        when (state) {
            is UpdateState.Ready, is UpdateState.Failed -> TextAction(stringResource(R.string.update_action), onUpdate)
            is UpdateState.NeedsPermission -> TextAction(stringResource(R.string.update_continue), onContinue)
            else -> {}
        }
        if (state !is UpdateState.Downloading) TextAction(stringResource(R.string.update_dismiss), { dismissed = true }, muted = true)
    }
}

/** Marks a check build (JAR_START set) on every screen, so it is never mistaken for the one friends get. Lets touches through. */
@Composable
fun CheckBuildRibbon(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.check_build), style = Jar.type.small,
        modifier = modifier.paperCard(PillShape).padding(horizontal = JarDims.gap, vertical = JarDims.tight),
    )
}
