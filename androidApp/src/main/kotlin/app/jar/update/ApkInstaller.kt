package app.jar.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ApkInstaller(private val context: Context) : Installer {
    override fun canInstall() = context.packageManager.canRequestPackageInstalls()

    override suspend fun download(url: String, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "preserves.apk")
        // Redirects (GitHub -> its CDN) are followed by default.
        HttpClient(OkHttp) { install(HttpTimeout) { connectTimeoutMillis = 30_000; socketTimeoutMillis = 30_000 } }.use { http ->
            http.prepareGet(url).execute { res ->
                if (!res.status.isSuccess()) error("HTTP ${res.status.value}")
                val total = res.contentLength() ?: -1L
                val ch = res.bodyAsChannel()
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var last = -1
                file.outputStream().use { out ->
                    while (true) {
                        val n = ch.readAvailable(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val p = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
                        if (p != last) { last = p; onProgress(p) }
                    }
                }
                if (total > 0 && done != total) error("truncated download")
            }
        }
        file
    }

    override suspend fun install(file: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        sessionId = id
        try {
            installer.openSession(id).use { session ->
                file.inputStream().use { input -> session.openWrite("preserves.apk", 0, file.length()).use { out -> input.copyTo(out); session.fsync(out) } }
                val result = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
                // Mutable: the system adds the status extras to this intent.
                val pending = PendingIntent.getBroadcast(context, id, result, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                session.commit(pending.intentSender)
            }
        } catch (e: Throwable) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    override fun showPendingConfirm(): Boolean {
        val confirm = pendingConfirm ?: return false
        pendingConfirm = null // once only
        return runCatching { context.startActivity(Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    override fun sessionAlive() = sessionId?.let { context.packageManager.packageInstaller.getSessionInfo(it) != null } ?: false

    companion object {
        /** Set by the activity while it is alive; the receiver hands the outcome to the flow. */
        @Volatile var onResult: ((Boolean) -> Unit)? = null

        /** The confirm the receiver started; the activity drops it on pause (the dialog showed), so only a blocked background start stays held. */
        @Volatile var pendingConfirm: Intent? = null

        @Volatile var sessionId: Int? = null

        fun permissionIntent(context: Context): Intent =
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
    }
}

/** Not exported: only our own PendingIntent reaches it. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") // the typed overload needs API 33; minSdk is 26
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm == null) { ApkInstaller.pendingConfirm = null; ApkInstaller.onResult?.invoke(false) } else {
                    ApkInstaller.pendingConfirm = confirm
                    runCatching { context.startActivity(Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> { ApkInstaller.pendingConfirm = null; ApkInstaller.onResult?.invoke(true) }
            else -> { ApkInstaller.pendingConfirm = null; ApkInstaller.onResult?.invoke(false) }
        }
    }
}
