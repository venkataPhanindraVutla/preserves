package app.jar.note

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.jar.R
import app.jar.ui.components.GlassButton
import app.jar.ui.components.TextAction
import app.jar.ui.theme.Jar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The system photo picker (no permission needed); the pick is scaled into the draft's folder. */
@Composable
fun PhotoAttachment(store: FileDraftStore, mediaId: String, file: String?, onFile: (String?) -> Unit, modifier: Modifier = Modifier) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { writeScaledJpeg(resolver, uri, store.folder(mediaId).resolve("photo.jpg")) }.getOrDefault(false)
            }
            failed = !ok
            if (ok) onFile("$mediaId/photo.jpg")
        }
    }
    Column(modifier) {
        GlassButton(
            stringResource(if (file == null) R.string.photo_add else R.string.photo_change),
            { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
        if (file != null) TextAction(stringResource(R.string.attach_remove_photo), { onFile(null) })
        if (failed) Text(stringResource(R.string.photo_failed), style = Jar.type.small)
    }
}
