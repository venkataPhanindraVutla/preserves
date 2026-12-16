package app.jar.note

/** Plays one voice note at a time from its bytes. */
interface VoicePlayer {
    /** Called on the main thread; any file work happens off it. False when playback could not start. [onDone] runs when it finishes by itself, not after [stop]. */
    suspend fun play(bytes: ByteArray, onDone: () -> Unit): Boolean
    fun stop()
}

/** For platforms with no player yet. */
object NoVoicePlayer : VoicePlayer {
    override suspend fun play(bytes: ByteArray, onDone: () -> Unit) = false
    override fun stop() {}
}
