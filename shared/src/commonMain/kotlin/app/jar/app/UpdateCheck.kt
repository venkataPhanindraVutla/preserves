package app.jar.app

import app.jar.account.KeyValueStore
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

private const val RELEASES = "https://api.github.com/repos/venkataPhanindraVutla/preserves/releases/latest"
private const val ASSET = "preserves.apk"
private val SEMVER = Regex("""^v?(\d{1,2})\.(\d{1,2})\.(\d{1,2})$""")

/** "1.1.0" or "v1.1.0" -> 10100 (MAJOR*10000 + MINOR*100 + PATCH, the formula in androidApp/build.gradle.kts); null if it isn't that shape. */
fun versionCodeOf(name: String): Int? {
    val (major, minor, patch) = SEMVER.matchEntire(name)?.destructured ?: return null
    return major.toInt() * 10000 + minor.toInt() * 100 + patch.toInt()
}

@Serializable
data class Release(val versionName: String, val versionCode: Int, val apkUrl: String)

@Serializable
private data class GhAsset(val name: String, @SerialName("browser_download_url") val url: String)

@Serializable
private data class GhRelease(@SerialName("tag_name") val tag: String, val draft: Boolean = false, val prerelease: Boolean = false, val assets: List<GhAsset> = emptyList())

/** Reads the newest GitHub release, at most once per 6 hours (the unauthenticated API allows 60 calls an hour per address). */
class UpdateCheck(private val http: HttpClient, private val store: KeyValueStore, private val clock: Clock) {
    private val json = Json { ignoreUnknownKeys = true }

    /** The newest published release, or null when none is usable or it can't be read and nothing is cached (an update check is never worth an error). */
    suspend fun latest(force: Boolean = false): Release? {
        val now = clock.now()
        val checkedAt = store.get(CHECKED_AT)?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (!force && checkedAt != null && now - checkedAt < 6.hours && now >= checkedAt) {
            return cached()
        }
        val release = try {
            val res = http.get(RELEASES) {
                header(HttpHeaders.Accept, "application/vnd.github+json")
                header(HttpHeaders.UserAgent, "Preserves/update-check")
            }
            if (!res.status.isSuccess()) return cached()
            parse(json.decodeFromString<GhRelease>(res.bodyAsText()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return cached() // checkedAt stays, so the next call retries
        }
        store.put(CHECKED_AT, now.toString())
        if (release == null) store.remove(CACHED) else store.put(CACHED, json.encodeToString(Release.serializer(), release))
        return release
    }

    private fun cached() = store.get(CACHED)?.let { runCatching { json.decodeFromString<Release>(it) }.getOrNull() }

    private fun parse(r: GhRelease): Release? {
        if (r.draft || r.prerelease) return null
        val code = versionCodeOf(r.tag) ?: return null
        val apk = r.assets.firstOrNull { it.name == ASSET }?.url ?: return null
        return Release(r.tag.removePrefix("v"), code, apk)
    }

    private companion object {
        const val CHECKED_AT = "update.checkedAt"
        const val CACHED = "update.release"
    }
}
