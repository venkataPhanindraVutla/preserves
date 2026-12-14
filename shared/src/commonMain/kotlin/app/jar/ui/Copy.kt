package app.jar.ui

import androidx.compose.runtime.Composable
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.note.JarKind
import jar.shared.generated.resources.*
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private fun Msg.res(): StringResource = when (this) {
    Msg.ENTER_FULL_EMAIL -> Res.string.msg_enter_full_email
    Msg.WRONG_CODE -> Res.string.msg_wrong_code
    Msg.RATE_LIMITED -> Res.string.msg_rate_limited
    Msg.NO_SIGNAL -> Res.string.msg_no_signal
    Msg.SOMETHING_WRONG -> Res.string.msg_something_wrong
    Msg.NO_CIRCLE_WITH_CODE -> Res.string.msg_no_circle_with_code
    Msg.NO_JAR_WITH_CODE -> Res.string.msg_no_jar_with_code
    Msg.JAR_FULL -> Res.string.msg_jar_full
    Msg.TOO_MANY_JOIN_TRIES -> Res.string.msg_too_many_join_tries
    Msg.ALREADY_MEMBER -> Res.string.msg_already_member
    Msg.NOTE_SEALED -> Res.string.msg_note_sealed
}

@Composable fun Notice.text(): String = stringResource(msg.res())

@Composable
fun JarKind.label(): String = stringResource(
    when (this) {
        JarKind.Beauty -> Res.string.kind_beauty
        JarKind.Worries -> Res.string.kind_worries
        JarKind.Firsts -> Res.string.kind_firsts
        JarKind.Lessons -> Res.string.kind_lessons
        JarKind.Letters -> Res.string.kind_letters
        JarKind.Songs -> Res.string.kind_songs
        JarKind.Places -> Res.string.kind_places
        JarKind.OutOfContext -> Res.string.kind_out_of_context
    },
)

/** "30 June, 8 pm" or "31 December, 8 pm": the next opening after [now]. */
@Composable
fun openingDate(now: kotlin.time.Instant): String {
    val month = app.jar.seal.Openings.next(now).toLocalDateTime(app.jar.seal.Openings.zone).month
    return stringResource(if (month == kotlinx.datetime.Month.JUNE) Res.string.opening_jun else Res.string.opening_dec)
}

@Composable
fun app.jar.note.Visibility.who(): String = stringResource(
    when (this) {
        app.jar.note.Visibility.Private -> Res.string.who_private
        app.jar.note.Visibility.Circle -> Res.string.who_circle
        app.jar.note.Visibility.Duo -> Res.string.who_duo
    },
)

/** "30 June" or "31 December": the next opening for notes written at [now] (nothing opens before notes start). */
@Composable
fun openingDay(now: kotlin.time.Instant): String {
    val at = maxOf(now, app.jar.seal.Openings.start)
    val month = app.jar.seal.Openings.next(at).toLocalDateTime(app.jar.seal.Openings.zone).month
    return stringResource(if (month == kotlinx.datetime.Month.JUNE) Res.string.opening_day_jun else Res.string.opening_day_dec)
}

/** The jar's prompt and the one word in it that is set in serif. */
@Composable
fun JarKind.prompt(): Pair<String, String> {
    val (p, a) = when (this) {
        JarKind.Beauty -> Res.string.prompt_beauty to Res.string.accent_beauty
        JarKind.Worries -> Res.string.prompt_worries to Res.string.accent_worries
        JarKind.Firsts -> Res.string.prompt_firsts to Res.string.accent_firsts
        JarKind.Lessons -> Res.string.prompt_lessons to Res.string.accent_lessons
        JarKind.Letters -> Res.string.prompt_letters to Res.string.accent_letters
        JarKind.Songs -> Res.string.prompt_songs to Res.string.accent_songs
        JarKind.Places -> Res.string.prompt_places to Res.string.accent_places
        JarKind.OutOfContext -> Res.string.prompt_out_of_context to Res.string.accent_out_of_context
    }
    return stringResource(p) to stringResource(a)
}
