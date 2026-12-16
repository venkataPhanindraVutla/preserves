package app.jar.account

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Profile(
    val id: String,
    @SerialName("display_name") val displayName: String,
    val avatar: String = "🫙",
)

class AuthFailure(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason { WRONG_OR_EXPIRED_CODE, RATE_LIMITED, NETWORK, OTHER }
}

/** Every message a screen can show. Android maps each to a string resource; [en] is the English source. */
enum class Msg(val en: String) {
    ENTER_FULL_EMAIL("Enter a full email address."),
    WRONG_CODE("That code didn't work. Check it or send a new one."),
    RATE_LIMITED("Too many tries. Wait a minute and send a new code."),
    NO_SIGNAL("No signal. Try again when you're back online."),
    SOMETHING_WRONG("Something went wrong. Try again."),
    NO_CIRCLE_WITH_CODE("No group with that code"),
    NO_JAR_WITH_CODE("No jar with that code"),
    JAR_FULL("This jar already has two people"),
    TOO_MANY_JOIN_TRIES("Too many tries. Try again in an hour."),
    ALREADY_MEMBER("You're already in that one."),
    NOTE_SEALED("This memory has sealed."),
    GROUP_HAS_NOTES("Its jars hold memories, so it can't be deleted."),
    NOT_IN_JAR("You're no longer in that jar."),
    NOT_IN_GROUP("You're no longer in that group."),
    JAR_NOT_STARTED("That jar was not started."),
    NOTE_NOT_DELETED("Your memory couldn't be deleted."),
}

/** [about] is the jar or group it is about, named where a screen shows more than one. */
data class Notice(val msg: Msg, val about: String? = null) {
    val en: String get() = msg.en
}

fun Throwable.notice(): Notice = Notice(
    when ((this as? AuthFailure)?.reason) {
        AuthFailure.Reason.WRONG_OR_EXPIRED_CODE -> Msg.WRONG_CODE
        AuthFailure.Reason.RATE_LIMITED -> Msg.RATE_LIMITED
        AuthFailure.Reason.NETWORK -> Msg.NO_SIGNAL
        else -> Msg.SOMETHING_WRONG
    },
)

fun normaliseEmail(raw: String): String = raw.trim().lowercase()
