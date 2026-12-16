package app.jar

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.widget.Toast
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.jar.update.ApkInstaller
import app.jar.update.UpdateFlow
import app.jar.ui.CheckBuildRibbon
import app.jar.ui.UpdateBanner
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.jar.account.googleIdToken
import app.jar.note.AndroidVoicePlayer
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
    private val showOpened = MutableStateFlow(false)
    private lateinit var updateFlow: UpdateFlow

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val backend = (application as JarApp).backend
        val installer = ApkInstaller(applicationContext)
        updateFlow = UpdateFlow({ backend.updates.latest() }, installer, BuildConfig.VERSION_CODE, lifecycleScope)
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
            showOpened = showOpened,
            onRemindersChanged = { scheduleReminders(it) },
            afterDrop = ::askToNotify,
            deletes = (application as JarApp).deletes,
            work = (application as JarApp).work,
            voice = AndroidVoicePlayer(applicationContext),
            backHandler = { enabled, onBack -> BackHandler(enabled, onBack) },
        )
        // Only a fresh launch: a recreated activity would replay the link.
        if (savedInstanceState == null) takeInvite(intent)
        // Re-planned on every open and on sign-in; cancelled on sign-out or account delete.
        // Signed in (at launch or later): that account's waiting drafts go up as soon as there is a network.
        lifecycleScope.launch {
            backend.auth.awaitLoaded()
            backend.auth.signedInUserId.collect {
                UploadDraftsWorker.signedIn(applicationContext, it)
                if (it == null) ReminderScheduler.cancelAll(applicationContext)
                else { ReminderScheduler.opening(applicationContext, Clock.System.now()); scheduleReminders() }
            }
        }
        ApkInstaller.onResult = updateFlow::installResult
        // Launch and every return to the app (also back from "Install unknown apps"); UpdateCheck itself limits GitHub calls to one per 6 hours.
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            // The confirm dialog pauses us: a hold that survives to the next resume was never shown.
            if (event == Lifecycle.Event.ON_PAUSE) ApkInstaller.pendingConfirm = null
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            updateFlow.permissionResult(installer.canInstall())
            updateFlow.resumed()
            lifecycleScope.launch { backend.auth.awaitLoaded(); updateFlow.refresh() }
        })
        setContent {
            val update by updateFlow.state.collectAsState()
            Box {
                App(graph)
                JarTheme {
                    UpdateBanner(update, updateFlow::update, { openSettings() }, { openLink(INSTALL_PAGE) }, Modifier.align(Alignment.TopCenter).systemBarsPadding().padding(16.dp))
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
        if (intent?.getBooleanExtra(EXTRA_OPENED, false) == true) showOpened.value = true
        intent?.data?.toString()?.let(::parseInvite)?.let { invite.value = it }
    }

    override fun onDestroy() {
        ApkInstaller.onResult = null
        super.onDestroy()
    }

    private fun openSettings() {
        try { startActivity(ApkInstaller.permissionIntent(this)) } catch (_: ActivityNotFoundException) { updateFlow.permissionResult(false) }
    }

    private fun openLink(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: ActivityNotFoundException) { /* no browser: nothing to open */ }
    }

    private fun copy(text: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show() // later versions say it themselves
    }

    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }

    companion object { const val EXTRA_JAR_ID = "jarId"; const val EXTRA_OPENED = "opened"; const val INSTALL_PAGE = "https://venkataphanindravutla.github.io/preserves/install.html" }
}
