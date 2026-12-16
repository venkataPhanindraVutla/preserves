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
    Msg.GROUP_HAS_NOTES -> Res.string.msg_group_has_notes
    Msg.NOT_IN_JAR -> Res.string.msg_not_in_jar
    Msg.NOT_IN_GROUP -> Res.string.msg_not_in_group
    Msg.JAR_NOT_STARTED -> Res.string.msg_jar_not_started
    Msg.NOTE_NOT_DELETED -> Res.string.msg_note_not_deleted
}

@Composable
fun Notice.text(): String = when {
    about == null -> stringResource(msg.res())
    msg == Msg.JAR_NOT_STARTED -> stringResource(Res.string.said_not_started, about)
    msg == Msg.NOTE_NOT_DELETED -> stringResource(Res.string.said_not_deleted, about)
    msg == Msg.NOT_IN_JAR || msg == Msg.NOT_IN_GROUP -> stringResource(Res.string.said_not_in, about)
    else -> stringResource(Res.string.said_about, about, stringResource(msg.res()))
}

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

/**
 * A jar's second line: "Worries · Sunday Gang", "Places · with Priya", "Beauty · just me". A jar with no name of its own
 * ([named] false) already shows its kind as its title, so its line is only who it is with: "Just me".
 */
@Composable
fun whoLine(kind: JarKind, named: Boolean, visibility: app.jar.note.Visibility, group: String?, friend: String?): String {
    val who = when (visibility) {
        app.jar.note.Visibility.Circle -> group
        app.jar.note.Visibility.Duo -> if (friend == null) stringResource(Res.string.who_line_friend) else stringResource(Res.string.who_line_with, friend)
        app.jar.note.Visibility.Private -> stringResource(Res.string.who_line_me)
    }
    return when {
        who == null -> kind.label()
        named -> stringResource(Res.string.jar_who_join, kind.label(), who)
        visibility == app.jar.note.Visibility.Circle -> who
        else -> who.replaceFirstChar { it.uppercase() }
    }
}

/** "30 June" or "31 December": the next opening for notes written at [now] (nothing opens before notes start). */
@Composable
fun openingDay(now: kotlin.time.Instant): String {
    val at = maxOf(now, app.jar.seal.Openings.start)
    val month = app.jar.seal.Openings.next(at).toLocalDateTime(app.jar.seal.Openings.zone).month
    return stringResource(if (month == kotlinx.datetime.Month.JUNE) Res.string.opening_day_jun else Res.string.opening_day_dec)
}

/** "1 note", "3 notes". */
@Composable
fun noteCount(n: Int): String = if (n == 1) stringResource(Res.string.opened_notes_one) else stringResource(Res.string.opened_notes, n)

/** "7 pm", "6:30 pm". */
@Composable
fun clockTime(t: kotlinx.datetime.LocalTime): String {
    val hour = (if (t.hour % 12 == 0) 12 else t.hour % 12).toString()
    val half = stringResource(if (t.hour < 12) Res.string.opened_am else Res.string.opened_pm)
    return stringResource(Res.string.clock_time, if (t.minute == 0) hour else "$hour:${t.minute.toString().padStart(2, '0')}", half)
}

/** The jar's prompt and the one word in it that is set in serif. [friend]: the jar is for two, so a letter is to the other one. */
@Composable
fun JarKind.prompt(friend: Boolean = false): Pair<String, String> {
    val (p, a) = when (this) {
        JarKind.Beauty -> Res.string.prompt_beauty to Res.string.accent_beauty
        JarKind.Worries -> Res.string.prompt_worries to Res.string.accent_worries
        JarKind.Firsts -> Res.string.prompt_firsts to Res.string.accent_firsts
        JarKind.Lessons -> Res.string.prompt_lessons to Res.string.accent_lessons
        JarKind.Letters -> if (friend) Res.string.prompt_letters_friend to Res.string.accent_letters_friend else Res.string.prompt_letters to Res.string.accent_letters
        JarKind.Songs -> Res.string.prompt_songs to Res.string.accent_songs
        JarKind.Places -> Res.string.prompt_places to Res.string.accent_places
        JarKind.OutOfContext -> Res.string.prompt_out_of_context to Res.string.accent_out_of_context
    }
    return stringResource(p) to stringResource(a)
}
