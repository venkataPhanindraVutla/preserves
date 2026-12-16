package app.jar.note

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.jar.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The system photo picker (no permission needed); the pick is scaled into the draft's folder. */
@Composable
fun rememberPhotoPick(store: FileDraftStore, mediaId: String, file: String?, onFile: (String?) -> Unit): PhotoPick {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            // A name of its own: the photo that was there stays until this is kept.
            val name = "photo-${System.currentTimeMillis()}.jpg"
            val ok = withContext(Dispatchers.IO) {
                runCatching { writeScaledJpeg(resolver, uri, store.folder(mediaId).resolve(name)) }.getOrDefault(false)
            }
            failed = !ok
            if (ok) onFile("$mediaId/$name")
        }
    }
    val preview by produceState<ImageBitmap?>(null, file) {
        value = file?.let { withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(store.file(it).path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull() } }
    }
    return PhotoPick(preview, if (failed) stringResource(R.string.photo_failed) else null) { failed = false; launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}
