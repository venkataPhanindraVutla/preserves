package app.jar.update

import app.jar.app.Release
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateFlowTest {
    private val apk = "https://github.com/venkataPhanindraVutla/preserves/releases/download/v1.2.0/preserves.apk"
    private val newer = Release("1.2.0", 10200, apk)

    private class Fake(var can: Boolean = true) : Installer {
        var gate: CompletableDeferred<Unit>? = null
        var failDownload = false
        val installed = mutableListOf<File>()
        val downloads = mutableListOf<String>()
        override fun canInstall() = can
        override suspend fun download(url: String, onProgress: (Int) -> Unit): File {
            downloads += url
            gate?.await()
            if (failDownload) error("offline")
            onProgress(50)
            return File("preserves.apk")
        }
        var confirmPending = false
        var confirmShown = 0
        override suspend fun install(file: File) { installed += file }
        var alive = false
        override fun showPendingConfirm() = confirmPending.also { if (it) { confirmShown++; confirmPending = false } }
        override fun sessionAlive() = alive
    }

    private fun TestScope.flow(release: Release?, fake: Fake = Fake(), current: Int = 10100) =
        UpdateFlow({ release }, fake, current, TestScope(UnconfinedTestDispatcher(testScheduler)))

    @Test
    fun refreshNewerIsReadyElseIdle() = runTest {
        val f = flow(newer); f.refresh(); assertEquals(UpdateState.Ready(newer), f.state.value)
        val same = flow(newer, current = 10200); same.refresh(); assertEquals(UpdateState.Idle, same.state.value)
        val older = flow(newer, current = 10300); older.refresh(); assertEquals(UpdateState.Idle, older.state.value)
        val none = flow(null); none.refresh(); assertEquals(UpdateState.Idle, none.state.value)
    }

    @Test
    fun onlyGithubHttpsIsDownloaded() = runTest {
        listOf(
            "http://github.com/x/preserves.apk", "https://evil.test/preserves.apk", "https://github.com.evil.test/p.apk",
            "https://objects.githubusercontent.com/p.apk", "https://user@evil.test/p.apk", "not a url", "file:///sdcard/p.apk",
        ).forEach {
            val f = flow(newer.copy(apkUrl = it)); f.refresh()
            assertEquals(UpdateState.Idle, f.state.value, it)
        }
    }

    @Test
    fun updateWithoutPermissionAsksOnceUntilTappedAgain() = runTest {
        val fake = Fake(can = false); val f = flow(newer, fake); f.refresh()
        f.update(); assertEquals(UpdateState.NeedsPermission(newer), f.state.value)
        f.permissionResult(false); assertEquals(UpdateState.Ready(newer), f.state.value)
        f.permissionResult(false); assertEquals(UpdateState.Ready(newer), f.state.value) // no loop
        assertTrue(fake.downloads.isEmpty())
        f.update(); assertEquals(UpdateState.NeedsPermission(newer), f.state.value)
    }

    @Test
    fun grantedPermissionDownloadsThenInstalls() = runTest {
        val fake = Fake(can = false).apply { gate = CompletableDeferred() }
        val f = flow(newer, fake); f.refresh(); f.update()
        fake.can = true; f.permissionResult(true)
        assertEquals(UpdateState.Downloading(newer, 0), f.state.value)
        fake.gate!!.complete(Unit)
        assertEquals(UpdateState.Installing(newer), f.state.value)
        assertEquals(listOf(apk), fake.downloads); assertEquals(1, fake.installed.size)
    }

    @Test
    fun updateWithPermissionStartsDownloadOnce() = runTest {
        val fake = Fake().apply { gate = CompletableDeferred() }
        val f = flow(newer, fake); f.refresh(); f.update(); f.update()
        assertEquals(1, fake.downloads.size)
    }

    @Test
    fun failedDownloadFails() = runTest {
        val f = flow(newer, Fake().apply { failDownload = true }); f.refresh(); f.update()
        assertEquals(UpdateState.Failed(newer), f.state.value)
    }

    @Test
    fun installResult() = runTest {
        val f = flow(newer); f.refresh(); f.update()
        assertEquals(UpdateState.Installing(newer), f.state.value)
        f.installResult(true); assertEquals(UpdateState.Installing(newer), f.state.value)
        f.installResult(false); assertEquals(UpdateState.Failed(newer), f.state.value)
        f.update(); assertEquals(UpdateState.Installing(newer), f.state.value) // retry from Failed
    }

    @Test
    fun refreshDoesNotDisturbAnInstall() = runTest {
        val f = flow(newer); f.refresh(); f.update()
        f.refresh(); assertEquals(UpdateState.Installing(newer), f.state.value)
    }

    @Test
    fun resumeWithNothingHeldAndSessionGoneFails() = runTest {
        val f = flow(newer); f.refresh(); f.update()
        f.resumed(); assertEquals(UpdateState.Failed(newer), f.state.value)
    }

    @Test
    fun resumeAfterConfirmWasShownWaitsForTheResult() = runTest {
        val fake = Fake().apply { alive = true }
        val f = flow(newer, fake); f.refresh(); f.update()
        f.resumed(); f.resumed()
        assertEquals(UpdateState.Installing(newer), f.state.value); assertEquals(0, fake.confirmShown)
    }

    @Test
    fun neverShownConfirmIsReshownOnce() = runTest {
        val fake = Fake().apply { confirmPending = true; alive = true }
        val f = flow(newer, fake); f.refresh(); f.update()
        f.resumed(); f.resumed()
        assertEquals(UpdateState.Installing(newer), f.state.value); assertEquals(1, fake.confirmShown)
    }

    @Test
    fun resumeOutsideInstallingChangesNothing() = runTest {
        val f = flow(newer); f.refresh(); f.resumed(); assertEquals(UpdateState.Ready(newer), f.state.value)
    }
}
