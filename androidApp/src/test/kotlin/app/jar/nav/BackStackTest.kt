package app.jar.nav

import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import app.jar.jar.Invite
import app.jar.note.JarKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackStackTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun backStackSurvivesRecreation() {
        val tester = StateRestorationTester(rule)
        var stack: SnapshotStateList<Route>? = null
        tester.setContent { stack = rememberBackStack() }
        stack!!.add(Route.JoinDuo(Invite.Duo("ABC123", "Priya", JarKind.Beauty)))
        stack!!.add(Route.JarR("j1"))
        tester.emulateSavedInstanceStateRestore()
        assertEquals(
            listOf(Route.Home, Route.JoinDuo(Invite.Duo("ABC123", "Priya", JarKind.Beauty)), Route.JarR("j1")),
            stack!!.toList(),
        )
    }

    @Test
    fun oldSavedStackWithCirclesFallsBackToHome() {
        val old = """[{"type":"app.jar.nav.Route.Circles"},{"type":"app.jar.nav.Route.Profile"}]"""
        assertEquals(listOf<Route>(Route.Home), BackStackSaver.restore(old)!!.toList())
    }
}
