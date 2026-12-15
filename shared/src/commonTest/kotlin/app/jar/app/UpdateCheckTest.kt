package app.jar.app

import app.jar.FakeClock
import app.jar.MapStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class UpdateCheckTest {
    private val apk = "https://github.com/venkataPhanindraVutla/preserves/releases/download/v1.2.0/preserves.apk"
    private fun body(tag: String = "v1.2.0", draft: Boolean = false, pre: Boolean = false, assets: String = """[{"name":"preserves.apk","browser_download_url":"$apk"}]""") =
        """{"tag_name":"$tag","draft":$draft,"prerelease":$pre,"assets":$assets,"id":7}"""

    private class Rig(val calls: MutableList<HttpRequestData>, val check: UpdateCheck, val clock: FakeClock)

    private fun rig(respond: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): Rig {
        val calls = mutableListOf<HttpRequestData>()
        val engine = MockEngine { req -> calls += req; respond(req) }
        val clock = FakeClock(Instant.parse("2027-01-01T00:00:00Z"))
        return Rig(calls, UpdateCheck(HttpClient(engine), MapStore(), clock), clock)
    }

    private fun ok(json: String): suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData =
        { respond(json, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }

    @Test
    fun versionCodes() {
        assertEquals(10100, versionCodeOf("1.1.0"))
        assertEquals(10203, versionCodeOf("v1.2.3"))
        assertNull(versionCodeOf("1.2"))
        assertNull(versionCodeOf("latest"))
        assertNull(versionCodeOf("1.100.0"))
    }

    @Test
    fun readsLatestRelease() = runTest {
        val r = rig(ok(body()))
        assertEquals(Release("1.2.0", 10200, apk), r.check.latest())
        val req = r.calls.single()
        assertEquals("https://api.github.com/repos/venkataPhanindraVutla/preserves/releases/latest", req.url.toString())
        assertEquals("application/vnd.github+json", req.headers[HttpHeaders.Accept])
        assertTrue(req.headers[HttpHeaders.UserAgent]!!.startsWith("Preserves/"))
    }

    @Test
    fun ignoresBadReleases() = runTest {
        listOf(
            body(assets = "[]"),
            body(assets = """[{"name":"other.zip","browser_download_url":"https://x.test/o.zip"}]"""),
            body(draft = true),
            body(pre = true),
            body(tag = "v1.2"),
        ).forEach { assertNull(rig(ok(it)).check.latest(), it) }
    }

    @Test
    fun failuresGiveNoRelease() = runTest {
        assertNull(rig { respondError(HttpStatusCode.Forbidden) }.check.latest())
        assertNull(rig { respondError(HttpStatusCode.InternalServerError) }.check.latest())
        assertNull(rig(ok("<html>not json")).check.latest())
        assertNull(rig { throw IOException("offline") }.check.latest())
    }

    @Test
    fun checksAtMostEvery6Hours() = runTest {
        val r = rig(ok(body()))
        r.check.latest()
        r.clock.t += 1.hours
        assertEquals(10200, r.check.latest()?.versionCode)
        assertEquals(1, r.calls.size)
        r.clock.t += 5.hours + 1.seconds
        r.check.latest()
        assertEquals(2, r.calls.size)
        r.check.latest(force = true)
        assertEquals(3, r.calls.size)
    }

    @Test
    fun failedRefreshKeepsTheCachedRelease() = runTest {
        var fail = false
        val r = rig { if (fail) respondError(HttpStatusCode.Forbidden) else respond(body(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }
        assertEquals(10200, r.check.latest()?.versionCode)
        fail = true
        r.clock.t += 7.hours
        assertEquals(10200, r.check.latest()?.versionCode)
        assertEquals(2, r.calls.size)
        r.check.latest() // checkedAt was not rewritten, so it tries again
        assertEquals(3, r.calls.size)
    }
}
