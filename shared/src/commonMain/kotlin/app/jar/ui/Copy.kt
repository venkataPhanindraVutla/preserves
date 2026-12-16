package app.jar.ui

import androidx.compose.runtime.Composable
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.HomeJar
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.jar.Jar
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.clock_time
import jar.shared.generated.resources.kind_beauty
import jar.shared.generated.resources.kind_firsts
import jar.shared.generated.resources.kind_lessons
import jar.shared.generated.resources.kind_letters
import jar.shared.generated.resources.kind_out_of_context
import jar.shared.generated.resources.kind_places
import jar.shared.generated.resources.kind_songs
import jar.shared.generated.resources.kind_worries
import jar.shared.generated.resources.msg_already_member
import jar.shared.generated.resources.msg_enter_full_email
import jar.shared.generated.resources.msg_group_has_notes
import jar.shared.generated.resources.msg_jar_full
import jar.shared.generated.resources.msg_jar_not_started
import jar.shared.generated.resources.msg_no_circle_with_code
import jar.shared.generated.resources.msg_no_jar_with_code
import jar.shared.generated.resources.msg_no_signal
import jar.shared.generated.resources.msg_not_in_group
import jar.shared.generated.resources.msg_not_in_jar
import jar.shared.generated.resources.msg_note_not_deleted
import jar.shared.generated.resources.msg_note_sealed
import jar.shared.generated.resources.msg_rate_limited
import jar.shared.generated.resources.msg_something_wrong
import jar.shared.generated.resources.msg_too_many_join_tries
import jar.shared.generated.resources.msg_wrong_code
import jar.shared.generated.resources.opened_am
import jar.shared.generated.resources.opened_notes
import jar.shared.generated.resources.opened_notes_one
import jar.shared.generated.resources.opened_pm
import jar.shared.generated.resources.opening_day_dec
import jar.shared.generated.resources.opening_dec
import jar.shared.generated.resources.said_about
import jar.shared.generated.resources.said_not_deleted
import jar.shared.generated.resources.said_not_in
import jar.shared.generated.resources.said_not_started
import jar.shared.generated.resources.who_line_friend
import jar.shared.generated.resources.who_line_me
import jar.shared.generated.resources.who_line_with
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

/** "31 December, 8 pm": when jars open, every year. */
@Composable
fun openingDate(): String = stringResource(Res.string.opening_dec)

/** "31 December". */
@Composable
fun openingDay(): String = stringResource(Res.string.opening_day_dec)

/** A jar's name. One started before Emoria without a name shows the kind it was: "Worries". */
@Composable
fun HomeJar.title(): String = name ?: kind.label()

@Composable
fun Jar.title(): String = name ?: kind.label()

/** Who a jar is with: "Sunday Gang", "With Priya", "Just you". */
@Composable
fun whoLine(visibility: Visibility, group: String?, friend: String?): String? = when (visibility) {
    Visibility.Circle -> group
    Visibility.Duo -> if (friend == null) stringResource(Res.string.who_line_friend) else stringResource(Res.string.who_line_with, friend)
    Visibility.Private -> stringResource(Res.string.who_line_me)
}

@Composable
fun HomeJar.who(): String? = whoLine(visibility, circleName, partnerName)

/** "1 memory", "3 memories". */
@Composable
fun memoryCount(n: Int): String = if (n == 1) stringResource(Res.string.opened_notes_one) else stringResource(Res.string.opened_notes, n)

/** "7 pm", "6:30 pm". */
@Composable
fun clockTime(t: kotlinx.datetime.LocalTime): String {
    val hour = (if (t.hour % 12 == 0) 12 else t.hour % 12).toString()
    val half = stringResource(if (t.hour < 12) Res.string.opened_am else Res.string.opened_pm)
    return stringResource(Res.string.clock_time, if (t.minute == 0) hour else "$hour:${t.minute.toString().padStart(2, '0')}", half)
}
