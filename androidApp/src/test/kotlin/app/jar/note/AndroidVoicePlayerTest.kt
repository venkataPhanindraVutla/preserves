package app.jar.note

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidVoicePlayerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val file = context.cacheDir.resolve("voice-play.m4a")

    @Test
    fun aCancelDuringTheWriteLeavesNoFile() = runBlocking {
        val player = AndroidVoicePlayer(context)
        val job = launch { player.play(ByteArray(1_000_000)) {} }
        yield()
        // This thread is blocked here, so the cancel always lands before play() can carry on from the write.
        val until = System.currentTimeMillis() + 5_000
        while (!file.exists() && System.currentTimeMillis() < until) Thread.sleep(1)
        check(file.exists())
        job.cancelAndJoin()
        assertFalse(file.exists())
    }
}
