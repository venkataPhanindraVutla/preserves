package app.jar

import android.content.Intent
import android.os.Bundle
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val backend = (application as JarApp).backend
        val drafts = FileDraftStore.at(applicationContext)
        // Anything left from last time goes up as soon as there is a network.
        UploadDraftsWorker.enqueue(applicationContext)
        val graph = AppGraph(
            auth = backend.auth,
            store = PrefsStore(applicationContext),
            googleIdToken = { googleIdToken(this, BuildConfig.GOOGLE_WEB_CLIENT_ID) },
            circles = backend.circles,
            jars = backend.jars,
            notes = backend.notes,
            drafts = drafts,
            enqueueUpload = { UploadDraftsWorker.enqueue(applicationContext) },
            media = { id -> androidNoteMedia(drafts, id) },
            online = { rememberOnline() },
            share = ::share,
            invite = invite,
            backHandler = { enabled, onBack -> BackHandler(enabled, onBack) },
        )
        // Only a fresh launch: a recreated activity would replay the link.
        if (savedInstanceState == null) takeInvite(intent)
        setContent { App(graph) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeInvite(intent)
    }

    private fun takeInvite(intent: Intent?) {
        intent?.data?.toString()?.let(::parseInvite)?.let { invite.value = it }
    }

    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }
}
