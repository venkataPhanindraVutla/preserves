package app.jar

import android.content.Context
import app.jar.account.KeyValueStore

/** Plain SharedPreferences: holds the sign-in step and the last good profile, nothing secret. */
class PrefsStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("jar", Context.MODE_PRIVATE)
    override fun get(key: String) = prefs.getString(key, null)
    override fun put(key: String, value: String) = prefs.edit().putString(key, value).apply()
    override fun remove(key: String) = prefs.edit().remove(key).apply()
}
