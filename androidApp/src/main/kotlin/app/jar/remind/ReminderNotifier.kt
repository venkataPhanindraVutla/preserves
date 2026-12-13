package app.jar.remind

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.jar.MainActivity
import app.jar.R
import app.jar.jar.Jar
import app.jar.note.JarKind

object ReminderNotifier {
    private const val CHANNEL = "weekly-reminder"
    private const val GENERIC_ID = 1

    fun kindName(context: Context, kind: JarKind): String = context.getString(
        when (kind) {
            JarKind.Beauty -> R.string.reminder_kind_beauty
            JarKind.Worries -> R.string.reminder_kind_worries
            JarKind.Firsts -> R.string.reminder_kind_firsts
            JarKind.Lessons -> R.string.reminder_kind_lessons
            JarKind.Letters -> R.string.reminder_kind_letters
            JarKind.Songs -> R.string.reminder_kind_songs
            JarKind.Places -> R.string.reminder_kind_places
            JarKind.OutOfContext -> R.string.reminder_kind_out_of_context
        },
    )

    /** One notification per jar; the jar id picks the id, so they do not collapse into one. */
    fun jarWaiting(context: Context, jar: Jar) =
        post(context, jar.id.hashCode() + 2, context.getString(R.string.reminder_jar, kindName(context, jar.kind)), jar.id)

    fun generic(context: Context) = post(context, GENERIC_ID, context.getString(R.string.reminder_generic), null)

    @SuppressLint("MissingPermission") // checked just below
    private fun post(context: Context, id: Int, text: String, jarId: String?) {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val manager = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .also { if (jarId != null) it.putExtra(MainActivity.EXTRA_JAR_ID, jarId) }
        val tap = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(
            id,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentText(text)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build(),
        )
    }
}
