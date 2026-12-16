package app.jar.note

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Plays a downloaded voice note through [VoiceSession]: the bytes go to one cache file, removed when it stops or finishes. */
class AndroidVoicePlayer(context: Context, private val session: VoiceSession = VoiceSession(context)) : VoicePlayer {
    private val file = File(context.cacheDir, "voice-play.m4a")

    // A file left by a run that was killed while playing.
    init { file.delete() }

    // The file is written off the main thread; VoiceSession (MediaPlayer) is only touched from the caller's thread.
    override suspend fun play(bytes: ByteArray, onDone: () -> Unit): Boolean {
        stop()
        val written = try {
            withContext(Dispatchers.IO) { file.writeBytes(bytes) }; true
        } catch (e: CancellationException) {
            file.delete()
            throw e
        } catch (e: IOException) { false }
        val started = written && session.play(file) { file.delete(); onDone() }
        if (!started) file.delete()
        return started
    }

    override fun stop() {
        session.release()
        file.delete()
    }
}
