package app.jar.remind

import android.app.NotificationManager
import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import app.jar.MainActivity
import app.jar.R
import app.jar.jar.HomeJar
import app.jar.jar.JarRepository
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.seal.Openings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpeningWorkerTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val opening = Openings.next(Openings.start)
    private val after = opening + 5.minutes

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        OpeningWorker.clock = object : Clock { override fun now() = after }
    }
    @After fun tearDown() { OpeningWorker.clock = Clock.System }

    private val sealed = HomeJar("a", null, null, JarKind.Beauty, Visibility.Private, memberCount = 1, droppedCount = 0, myDropped = false, nextOpening = opening, sealedCount = 3)
    private val opened = sealed.copy(nextOpening = opening + 365.days, openedAt = opening, openedCount = 3, sealedCount = 0)

    private fun news(vararg jars: HomeJar, at: Instant = after, signedIn: Boolean = true) = runBlocking {
        openingNews(at, { signedIn }, object : JarRepository by Jars(emptySet()) { override suspend fun mine() = jars.toList() })
    }

    @Test fun jarsThatOpenedAreNews() = assertEquals(OpeningNews.Opened, news(sealed.copy(id = "b"), opened))
    /** The phone's clock can be a moment ahead of the server's. */
    @Test fun aJarWithMemoriesThatIsDueIsLookedAtAgain() = assertEquals(OpeningNews.NotYet, news(sealed))
    @Test fun anEmptyJarIsNoNews() = assertEquals(OpeningNews.Nothing, news(sealed.copy(sealedCount = 0)))
    @Test fun noJarsIsNoNews() = assertEquals(OpeningNews.Nothing, news())
    @Test fun signedOutIsNoNews() = assertEquals(OpeningNews.Nothing, news(opened, signedIn = false))
    /** A phone that was off all week is not told late. */
    @Test fun aWeekLaterItIsNoNews() = assertEquals(OpeningNews.Nothing, news(opened, at = opening + 8.days))

    private fun queued() = WorkManager.getInstance(context).getWorkInfosForUniqueWork(ReminderScheduler.OPENING).get().filter { !it.state.isFinished }

    @Test
    fun oneIsQueuedForTheOpeningHoweverOftenTheAppStarts() {
        ReminderScheduler.opening(context, opening - 5.hours)
        val first = queued().single()
        assertEquals(WorkInfo.State.ENQUEUED, first.state)
        assertEquals(5.hours.inWholeMilliseconds, first.initialDelayMillis)
        ReminderScheduler.opening(context, opening - 1.hours)
        assertEquals(first.id, queued().single().id)
    }

    @Test
    fun theWeeklyRemindersLeaveItAloneAndSigningOutDoesNot() {
        ReminderScheduler.opening(context, opening - 5.hours)
        runBlocking { ReminderScheduler.apply(context, emptyList(), opening - 5.hours) }
        assertEquals(1, queued().size)
        ReminderScheduler.cancelAll(context)
        assertEquals(0, queued().size)
    }

    private fun run(attempt: Int) = runBlocking { TestListenableWorkerBuilder<OpeningWorker>(context).setRunAttemptCount(attempt).build().doWork() }

    // The test app has no Supabase URL, so the server can't be asked.
    @Test
    fun withNoAnswerItTriesAgainThenWaitsForNextYear() {
        assertEquals(ListenableWorker.Result.retry(), run(0))
        assertEquals(0, queued().size)
        assertEquals(ListenableWorker.Result.success(), run(11))
        assertEquals((Openings.next(after) - after).inWholeMilliseconds, queued().single().initialDelayMillis)
    }

    @Test
    fun itsTapLeadsToWhatOpened() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        ReminderNotifier.opened(context)
        val posted = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals(context.getString(R.string.opening_title), posted.extras.getString("android.title"))
        assertTrue(shadowOf(posted.contentIntent).savedIntent.getBooleanExtra(MainActivity.EXTRA_OPENED, false))
    }
}
