package app.jar

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import app.jar.jar.Jar
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.remind.ReminderNotifier
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ManifestTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    // Compose keeps state through these, so rotating never closes the drop sheet or loses typed text.
    @Test
    fun activityHandlesConfigChangesItself() {
        val info = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        val wanted = ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE or ActivityInfo.CONFIG_SCREEN_LAYOUT or
            ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE or ActivityInfo.CONFIG_KEYBOARD_HIDDEN or ActivityInfo.CONFIG_UI_MODE or
            ActivityInfo.CONFIG_DENSITY or ActivityInfo.CONFIG_FONT_SCALE or ActivityInfo.CONFIG_LOCALE or ActivityInfo.CONFIG_LAYOUT_DIRECTION
        assertEquals(wanted, info.configChanges and wanted)
    }

    @Test
    fun reminderUsesTheMonochromeIcon() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        ReminderNotifier.jarWaiting(context, Jar("j1", "c1", JarKind.Beauty, Visibility.Circle))
        val posted = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals(R.drawable.ic_notify, posted.smallIcon.resId)
    }
}
