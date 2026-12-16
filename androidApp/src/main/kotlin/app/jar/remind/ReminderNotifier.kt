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
    private const val OPENING_CHANNEL = "opening-day"
    private const val GENERIC_ID = 1
    private const val OPENING_ID = 0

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
        post(context, jar.id.hashCode() + 2, context.getString(R.string.reminder_jar, jar.name ?: kindName(context, jar.kind))) { putExtra(MainActivity.EXTRA_JAR_ID, jar.id) }

    fun generic(context: Context) = post(context, GENERIC_ID, context.getString(R.string.reminder_generic))

    /** The jars have opened: one notification for all of them, leading to what opened. */
    fun opened(context: Context) = post(context, OPENING_ID, context.getString(R.string.opening_text), context.getString(R.string.opening_title), OPENING_CHANNEL, R.string.opening_channel) { putExtra(MainActivity.EXTRA_OPENED, true) }

    @SuppressLint("MissingPermission") // checked just below
    private fun post(
        context: Context, id: Int, text: String, title: String? = null, channel: String = CHANNEL, channelName: Int = R.string.reminder_channel,
        extras: Intent.() -> Unit = {},
    ) {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val manager = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(channel, context.getString(channelName), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply(extras)
        val tap = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(
            id,
            NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build(),
        )
    }
}
