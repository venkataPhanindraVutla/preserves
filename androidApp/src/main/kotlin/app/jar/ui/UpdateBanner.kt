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
import app.jar.app.AppVersion
import app.jar.ui.components.TextAction
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.glass

/** A glass strip when the server has a newer APK with a link; tap opens the link, "Not now" hides it until the app restarts. */
@Composable
fun UpdateBanner(latest: AppVersion?, current: Int, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    var dismissed by remember { mutableStateOf(false) }
    if (dismissed || latest == null || latest.versionCode <= current || latest.url.isBlank()) return
    Row(
        modifier.fillMaxWidth().glass(PaneShape),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            stringResource(R.string.update_available), style = Jar.type.body,
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = JarDims.touch).clickable(role = Role.Button) { onOpen(latest.url) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
        TextAction(stringResource(R.string.update_dismiss), { dismissed = true }, muted = true)
    }
}
