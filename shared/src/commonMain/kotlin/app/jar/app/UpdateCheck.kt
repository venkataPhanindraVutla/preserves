package app.jar.app

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AppVersion(@SerialName("version_code") val versionCode: Int, val url: String)

class UpdateCheck(private val client: SupabaseClient) {
    /** The newest published version, or null if it can't be read (an update check is never worth an error). */
    suspend fun latest(): AppVersion? = try {
        client.from("app_version").select { filter { eq("id", 1) } }.decodeSingleOrNull<AppVersion>()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
