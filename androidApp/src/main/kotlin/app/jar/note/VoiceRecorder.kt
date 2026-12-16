package app.jar.note

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import app.jar.R
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val VOICE_MAX_SECONDS = 30

/** One recording or playback at a time. Thin over MediaRecorder and MediaPlayer, which Robolectric cannot drive. */
class VoiceSession(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null

    /** Records AAC into [out]; [onLimit] fires when the 30 s limit stops it. False if the microphone could not start. */
    fun start(out: File, onLimit: () -> Unit): Boolean {
        release()
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            r.setMaxDuration(VOICE_MAX_SECONDS * 1000)
            r.setOutputFile(out.path)
            r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onLimit() }
            r.prepare()
            r.start()
            recorder = r
            true
        } catch (e: Exception) {
            r.release()
            false
        }
    }

    /** Stops recording; false when nothing usable was captured (a tap that was too short). */
    fun stop(): Boolean {
        val r = recorder ?: return false
        recorder = null
        return try { r.stop(); true } catch (e: RuntimeException) { false } finally { r.release() }
    }

    fun play(file: File, onDone: () -> Unit): Boolean {
        release()
        return try {
            player = MediaPlayer().apply { setDataSource(file.path); prepare(); setOnCompletionListener { onDone() }; start() }
            true
        } catch (e: Exception) { release(); false }
    }

    fun release() {
        player?.release(); player = null
        recorder?.let { runCatching { it.stop() }; it.release() }; recorder = null
    }
}

/** Records up to 30 s, and plays it back. The microphone is asked for only when recording is tapped. */
@Composable
fun rememberVoicePick(store: FileDraftStore, mediaId: String, file: String?, onFile: (String?) -> Unit): VoicePick {
    val context = LocalContext.current
    val session = remember { VoiceSession(context) }
    var recording by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<Int?>(null) }
    // A name of its own: the voice that was there stays until this is kept.
    var name by remember { mutableStateOf("") }
    DisposableEffect(Unit) { onDispose(session::release) }

    fun finish() {
        recording = false
        if (session.stop()) onFile("$mediaId/$name") else { notice = R.string.voice_failed }
    }
    fun record() {
        notice = null; seconds = 0; playing = false; name = "voice-${System.currentTimeMillis()}.m4a"
        if (session.start(store.folder(mediaId).resolve(name), ::finish)) recording = true else notice = R.string.voice_failed
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) record() else notice = R.string.voice_denied }
    LaunchedEffect(recording) { while (recording) { delay(1000); seconds++ } }

    val local = file?.let { runCatching { store.file(it) }.getOrNull() }?.takeIf { it.exists() }
    return VoicePick(
        seconds = if (recording) seconds else null, playing = playing, problem = notice?.let { stringResource(it) },
        record = {
            when {
                recording -> finish()
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> record()
                else -> ask.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        hear = local?.let { { if (playing) { session.release(); playing = false } else playing = session.play(it) { playing = false } } },
    )
}
