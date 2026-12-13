package app.jar.jar

import app.jar.note.JarKind

/** An app link someone shared. [from] and [kind] are display-only hints on duo links: a jar is invisible until you are in it. */
sealed interface Invite {
    val code: String
    data class Circle(override val code: String) : Invite
    @kotlinx.serialization.Serializable data class Duo(override val code: String, val from: String? = null, val kind: JarKind? = null) : Invite
}

private const val SCHEME = "app.jar://"
private const val MAX_FROM = 40

/** Every whitespace character dropped and upper case, like join_circle and join_jar in SQL: "ab 12cd" is AB12CD. */
fun cleanCode(raw: String) = raw.filterNot { it.isWhitespace() }.uppercase()

fun parseInvite(link: String): Invite? {
    val rest = link.trim().takeIf { it.startsWith(SCHEME, ignoreCase = true) }?.substring(SCHEME.length) ?: return null
    val (path, query) = rest.substringBefore('#').let { it.substringBefore('?') to it.substringAfter('?', "") }
    val parts = path.split('/', limit = 2)
    val code = cleanCode(percentDecode(parts.getOrElse(1) { "" }).trim('/'))
    if (code.isEmpty()) return null
    return when (parts[0].lowercase()) {
        "join" -> Invite.Circle(code)
        "duo" -> {
            val args = query.split('&').filter { it.contains('=') }.associate { it.substringBefore('=') to percentDecode(it.substringAfter('='), plusIsSpace = true) }
            Invite.Duo(
                code,
                from = args["from"]?.filter { !it.isISOControl() }?.trim()?.take(MAX_FROM)?.ifEmpty { null },
                kind = JarKind.entries.firstOrNull { it.key == args["kind"] },
            )
        }
        else -> null
    }
}

fun circleLink(code: String) = "${SCHEME}join/$code"

/** [Jar.inviteLink] plus the display-only hints. */
fun duoShareLink(jar: Jar, fromName: String): String? =
    jar.inviteLink?.let { "$it?from=${percentEncode(fromName.trim().take(MAX_FROM))}&kind=${jar.kind.key}" }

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
