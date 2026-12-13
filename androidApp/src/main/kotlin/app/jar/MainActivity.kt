package app.jar

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import app.jar.remind.MutedCircles
import app.jar.remind.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.time.Clock
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.jar.app.AppVersion
import app.jar.ui.CheckBuildRibbon
import app.jar.ui.UpdateBanner
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.jar.account.googleIdToken
import app.jar.note.FileDraftStore
import app.jar.note.UploadDraftsWorker
import app.jar.note.androidNoteMedia
import app.jar.note.rememberOnline
import app.jar.jar.Invite
import app.jar.jar.parseInvite
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val invite = MutableStateFlow<Invite?>(null)
    private val openJar = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val backend = (application as JarApp).backend
        val drafts = FileDraftStore.at(applicationContext)
        val graph = AppGraph(
            auth = backend.auth,
            store = PrefsStore(applicationContext),
            googleIdToken = { googleIdToken(this, BuildConfig.GOOGLE_WEB_CLIENT_ID) },
            circles = backend.circles,
            jars = backend.jars,
            notes = backend.notes,
            drafts = drafts,
            enqueueUpload = { UploadDraftsWorker.enqueue(applicationContext) },
            cancelUpload = { UploadDraftsWorker.cancel(applicationContext) },
            media = { id -> androidNoteMedia(drafts, id) },
            online = { rememberOnline() },
            share = ::share,
            copy = ::copy,
            invite = invite,
            openJar = openJar,
            onRemindersChanged = { scheduleReminders(it) },
            afterDrop = ::askToNotify,
            backHandler = { enabled, onBack -> BackHandler(enabled, onBack) },
        )
        // Only a fresh launch: a recreated activity would replay the link.
        if (savedInstanceState == null) takeInvite(intent)
        // Re-planned on every open and on sign-in; cancelled on sign-out or account delete.
        // Signed in (at launch or later): that account's waiting drafts go up as soon as there is a network.
        lifecycleScope.launch {
            backend.auth.awaitLoaded()
            backend.auth.signedInUserId.collect {
                if (it == null) ReminderScheduler.cancelAll(applicationContext) else { scheduleReminders(); UploadDraftsWorker.enqueue(applicationContext) }
            }
        }
        setContent {
            // Once per launch; a failed check is simply no banner.
            val latest by produceState<AppVersion?>(null) { backend.auth.awaitLoaded(); value = backend.updates.latest() }
            Box {
                App(graph)
                JarTheme {
                    UpdateBanner(latest, BuildConfig.VERSION_CODE, ::openLink, Modifier.align(Alignment.TopCenter).systemBarsPadding().padding(16.dp))
                    if (Openings.checkBuild) CheckBuildRibbon(Modifier.align(Alignment.TopCenter).systemBarsPadding())
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeInvite(intent)
    }

    private fun scheduleReminders(changed: String? = null) {
        val app = application as JarApp
        lifecycleScope.launch {
            try {
                app.backend.auth.awaitLoaded()
                val circles = app.backend.circles.mine()
                ReminderScheduler.apply(applicationContext, ReminderScheduler.slots(circles, MutedCircles(PrefsStore(applicationContext)).ids()), Clock.System.now(), replace = setOfNotNull(changed?.let { "remind-circle-$it" }))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { /* signed out or offline: the work already queued keeps running */ }
        }
    }

    /** Once, after the first successful drop; the system dialog only exists on Android 13+. */
    private fun askToNotify() {
        val prefs = PrefsStore(applicationContext)
        if (Build.VERSION.SDK_INT < 33 || prefs.get("notify_asked") != null) return
        prefs.put("notify_asked", "1")
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
    }

    private fun takeInvite(intent: Intent?) {
        intent?.getStringExtra(EXTRA_JAR_ID)?.let { openJar.value = it }
        intent?.data?.toString()?.let(::parseInvite)?.let { invite.value = it }
    }

    private fun openLink(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: ActivityNotFoundException) { /* no browser: nothing to open */ }
    }

    private fun copy(text: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
    }

    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }

    companion object { const val EXTRA_JAR_ID = "jarId" }
}
