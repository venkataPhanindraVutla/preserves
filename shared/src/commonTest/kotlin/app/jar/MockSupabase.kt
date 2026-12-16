package app.jar

import app.jar.backend.createSupabase
import io.github.jan.supabase.SupabaseClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf

/** A Supabase client whose HTTP calls go to [handler]; records each request path and body. */
class MockSupabase(private val handler: MockRequestHandleScope.(path: String, body: String) -> HttpResponseData) {
    val calls = mutableListOf<Pair<String, String>>()
    /** Each request's full URL, with its query. */
    val urls = mutableListOf<String>()
    val client: SupabaseClient = createSupabase(
        "https://test.supabase.co", "anon",
        engine = MockEngine { req: HttpRequestData ->
            val body = req.body.toByteArray().decodeToString()
            calls += req.url.encodedPath to body
            urls += req.url.toString()
            handler(req.url.encodedPath, body)
        },
        persistSession = false,
    )
}

fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
