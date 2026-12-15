package app.jar.jar

import androidx.compose.runtime.Composable
import app.jar.note.JarKind
import app.jar.seal.Openings
import app.jar.ui.label
import app.jar.ui.openingDate
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.circle_share
import jar.shared.generated.resources.share_duo
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** An app link someone shared. [from], [name] and [kind] are display-only hints: a jar or circle is invisible until you are in it. */
sealed interface Invite {
    val code: String
    @kotlinx.serialization.Serializable data class Circle(override val code: String, val from: String? = null, val name: String? = null) : Invite
    @kotlinx.serialization.Serializable data class Duo(override val code: String, val from: String? = null, val kind: JarKind? = null) : Invite
}

/** The one invite base: `?j=CODE` for a duo jar, `?c=CODE` for a circle. The static page there shows the code and an Open button to people without the app. */
const val INVITE_BASE = "https://venkataphanindravutla.github.io/preserves/p/"
private const val SCHEME = "app.jar://"
private const val HOST = "venkataphanindravutla.github.io"
private const val MAX_FROM = 40

/** Every whitespace character dropped and upper case, like join_circle and join_jar in SQL: "ab 12cd" is AB12CD. */
fun cleanCode(raw: String) = raw.filterNot { it.isWhitespace() }.uppercase()

/** Both https forms (host match ignores case) and the older `app.jar://` forms; anything else is null. */
fun parseInvite(link: String): Invite? {
    val rest = link.trim().substringBefore('#')
    val query: String
    val circle: Boolean
    var tail = ""
    when {
        rest.startsWith(SCHEME, ignoreCase = true) -> {
            val r = rest.substring(SCHEME.length)
            circle = when (r.substringBefore('/').substringBefore('?').lowercase()) { "join" -> true; "duo" -> false; else -> return null }
            tail = r.substringAfter('/', "")
            query = tail.substringAfter('?', "")
        }
        rest.startsWith("https://", ignoreCase = true) -> {
            val r = rest.substring("https://".length)
            val host = r.substringBefore('/').substringBefore('?')
            val path = r.substring(host.length).substringBefore('?')
            if (!host.equals(HOST, ignoreCase = true) || path != "/preserves/p/" && path != "/preserves/p/index.html") return null
            query = r.substringAfter('?', "")
            val keys = query.split('&').map { it.substringBefore('=') }
            if ("j" in keys == ("c" in keys)) return null
            circle = "c" in keys
        }
        else -> return null
    }
    val args = query.split('&').filter { it.contains('=') }.associate { it.substringBefore('=') to percentDecode(it.substringAfter('='), plusIsSpace = true) }
    val code = cleanCode(if (rest.startsWith(SCHEME, ignoreCase = true)) percentDecode(tail.substringBefore('?')).trim('/') else args[if (circle) "c" else "j"].orEmpty())
    if (code.isEmpty()) return null
    fun hint(key: String) = args[key]?.filter { !it.isISOControl() }?.trim()?.take(MAX_FROM)?.ifEmpty { null }
    return if (circle) Invite.Circle(code, hint("from"), hint("name"))
    else Invite.Duo(code, hint("from"), JarKind.entries.firstOrNull { it.key == args["kind"] })
}

fun circleLink(code: String) = "${INVITE_BASE}?c=$code"

/** [circleLink] plus the display-only hints. */
fun circleShareLink(circle: app.jar.circle.Circle, fromName: String) =
    "${circleLink(circle.code)}&from=${percentEncode(fromName.trim().take(MAX_FROM))}&name=${percentEncode(circle.name.trim().take(MAX_FROM))}"

/** [Jar.inviteLink] plus the display-only hints. */
fun duoShareLink(jar: Jar, fromName: String): String? =
    jar.inviteLink?.let { "$it&from=${percentEncode(fromName.trim().take(MAX_FROM))}&kind=${jar.kind.key}" }

/** The message that goes with a duo link; the date is the first opening after [now] (or after the start), never a past one. */
@Composable
fun duoShareText(jar: Jar, myName: String, now: Instant): String =
    stringResource(Res.string.share_duo, jar.kind.label(), openingDate(maxOf(now, Openings.start)), duoShareLink(jar, myName).orEmpty())

@Composable
fun circleShareText(circle: app.jar.circle.Circle, myName: String, now: Instant): String =
    stringResource(Res.string.circle_share, circle.name, openingDate(maxOf(now, Openings.start)), circleShareLink(circle, myName))

private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

internal fun percentEncode(s: String): String = buildString {
    for (b in s.encodeToByteArray()) {
        val c = b.toInt().toChar()
        if (b >= 0 && c in UNRESERVED) append(c) else append('%').append("0123456789ABCDEF"[(b.toInt() shr 4) and 15]).append("0123456789ABCDEF"[b.toInt() and 15])
    }
}

internal fun percentDecode(s: String, plusIsSpace: Boolean = false): String {
    val out = ArrayList<Byte>()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        val hex = if (c == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
        when {
            hex != null -> { out += hex.toByte(); i += 3 }
            c == '+' && plusIsSpace -> { out += ' '.code.toByte(); i++ }
            else -> { out.addAll(c.toString().encodeToByteArray().toList()); i++ }
        }
    }
    return out.toByteArray().decodeToString()
}
