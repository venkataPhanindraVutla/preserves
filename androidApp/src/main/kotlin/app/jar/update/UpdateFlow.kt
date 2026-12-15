package app.jar.update

import app.jar.app.Release
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Ready(val release: Release) : UpdateState
    data class NeedsPermission(val release: Release) : UpdateState
    data class Downloading(val release: Release, val percent: Int) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val release: Release) : UpdateState
}

/** The Android side of an update, so the flow below runs in plain unit tests. */
interface Installer {
    fun canInstall(): Boolean
    suspend fun download(url: String, onProgress: (Int) -> Unit): File
    suspend fun install(file: File)
    /** Shows a held, never-shown system confirm (a background start was blocked), once; false when none is held. */
    fun showPendingConfirm(): Boolean
    /** Whether the install session still exists, i.e. a result may yet arrive. */
    fun sessionAlive(): Boolean
}

/** Only GitHub itself may name the APK (its redirects to the CDN are followed by the download). */
internal fun trustedApkUrl(url: String): Boolean =
    runCatching { URI(url).let { it.scheme == "https" && it.host == "github.com" && it.userInfo == null } }.getOrDefault(false)

/** Idle -> Ready -> (NeedsPermission ->) Downloading -> Installing, or Failed. Every step past Ready needs a new tap, so there is no prompt loop. */
class UpdateFlow(
    private val check: suspend () -> Release?,
    private val installer: Installer,
    private val current: Int,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state
    private val checking = AtomicBoolean(false)

    /** Launch and resume both call this; one fetch at a time, and a running install or a shown failure is left alone. */
    suspend fun refresh() {
        if (!checking.compareAndSet(false, true)) return
        try {
            val r = check()?.takeIf { it.versionCode > current && trustedApkUrl(it.apkUrl) }
            _state.update { if (it is UpdateState.Idle || it is UpdateState.Ready) r?.let(UpdateState::Ready) ?: UpdateState.Idle else it }
        } finally { checking.set(false) }
    }

    fun update() {
        val release = when (val s = _state.value) { is UpdateState.Ready -> s.release; is UpdateState.Failed -> s.release; else -> return }
        if (installer.canInstall()) download(release) else _state.value = UpdateState.NeedsPermission(release)
    }

    /** Back from "Install unknown apps". */
    fun permissionResult(granted: Boolean) {
        val s = _state.value as? UpdateState.NeedsPermission ?: return
        if (granted) download(s.release) else _state.value = UpdateState.Ready(s.release)
    }

    /** Android refuses a different signature, low storage or a cancel; all of them land here. Success restarts the app. */
    fun installResult(ok: Boolean) {
        val s = _state.value as? UpdateState.Installing ?: return
        if (!ok) _state.value = UpdateState.Failed(s.release)
    }

    /** Back in the app while still Installing: show a confirm that never appeared; fail only when the session is gone with no result. */
    fun resumed() {
        val s = _state.value as? UpdateState.Installing ?: return
        if (!installer.showPendingConfirm() && !installer.sessionAlive()) _state.value = UpdateState.Failed(s.release)
    }

    private fun download(release: Release) {
        _state.value = UpdateState.Downloading(release, 0)
        scope.launch {
            try {
                val file = installer.download(release.apkUrl) { p -> _state.value = UpdateState.Downloading(release, p) }
                _state.value = UpdateState.Installing(release)
                installer.install(file)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = UpdateState.Failed(release)
            }
        }
    }
}
