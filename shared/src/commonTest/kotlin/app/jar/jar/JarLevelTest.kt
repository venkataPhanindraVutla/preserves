package app.jar.jar

import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.seal.Openings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days

class JarLevelTest {
    private val now = Openings.start
    private fun jar(v: Visibility, sealed: Int?) = HomeJar("j1", null, null, JarKind.Beauty, v, memberCount = 2, droppedCount = 1, myDropped = true, nextOpening = now, sealedCount = sealed)

    @Test
    fun aJarInAListIsAsFullAsOnItsOwnScreen() {
        for (n in listOf(0, 1, 5, 20, 27, 90)) {
            assertEquals(jarLevel(jar(Visibility.Duo, n).toJar(), JarSummary(0, n, 0, false, now)), jar(Visibility.Duo, n).level(now), "$n notes")
            assertEquals(jarLevel(jar(Visibility.Private, n).toJar(), JarSummary(n, 99, 0, false, now)), jar(Visibility.Private, n).level(now), "$n of mine")
        }
        assertEquals(1 / 27f, jar(Visibility.Private, 1).level(now))
    }

    @Test
    fun aListAnOlderVersionSavedIsDrawnAsItWas() = assertEquals(0.1f + 0.5f / 2, jar(Visibility.Duo, null).level(now))

    @Test
    fun anOpenedJarShowsWhatThereIsToRead() {
        val opened = jar(Visibility.Duo, 1).copy(openedAt = now, openedCount = 9)
        assertEquals(9 / 27f, opened.level(now))
        assertEquals(1 / 27f, opened.level(now + 8.days)) // its week is over: the notes sealed since
    }
}
