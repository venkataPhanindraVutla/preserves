package app.jar.remind

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalTime
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderWorkerRunTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        ReminderWorker.clock = object : Clock { override fun now() = Instant.parse("2027-01-06T19:00:00+05:30") }
    }

    @After fun tearDown() { ReminderWorker.clock = Clock.System }

    // The test app has no Supabase URL, so the backend cannot start: the run must still end in success.
    @Test
    fun failureStillReturnsSuccess() {
        val worker = TestListenableWorkerBuilder<ReminderWorker>(context)
            .setInputData(ReminderWorker.input(Slot("remind-circle-c1", "c1", 3, LocalTime(18, 0)))).build()
        val result = runCatching { runBlocking { withTimeout(20_000) { worker.doWork() } } }
        assertEquals(ListenableWorker.Result.success(), result.getOrNull(), result.exceptionOrNull()?.toString())
    }
}
