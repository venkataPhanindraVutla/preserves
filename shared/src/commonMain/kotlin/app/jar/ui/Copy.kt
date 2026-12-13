package app.jar.ui

import androidx.compose.runtime.Composable
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.note.JarKind
import jar.shared.generated.resources.*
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
