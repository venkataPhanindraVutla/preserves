package app.jar.note

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** The Android pickers for one note's draft folder. */
fun androidNoteMedia(store: FileDraftStore, mediaId: String) = NoteMedia(
    photo = { file, onFile, m -> PhotoAttachment(store, mediaId, file, onFile, m) },
    voice = { file, onFile, m -> VoiceAttachment(store, mediaId, file, onFile, m) },
    place = { lat, lng, onMove, m -> PlacePicker(lat, lng, onMove, m) },
)

/** Whether the phone has a network right now, updated as it changes. Editing a sent note needs one. */
@Composable
fun rememberOnline(): Boolean {
    val cm = LocalContext.current.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    var online by remember { mutableStateOf(cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) }
    DisposableEffect(cm) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) { online = false }
        }
        cm.registerDefaultNetworkCallback(callback)
        onDispose { cm.unregisterNetworkCallback(callback) }
    }
    return online
}
