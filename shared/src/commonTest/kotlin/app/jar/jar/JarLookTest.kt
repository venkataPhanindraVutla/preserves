package app.jar.jar

import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.seal.Openings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class JarLookTest {
    private val now = Openings.start
    private fun jar(v: Visibility, sealed: Int?) = HomeJar("j1", null, null, JarKind.Beauty, v, memberCount = 2, droppedCount = 1, myDropped = true, nextOpening = now, sealedCount = sealed)

    @Test
    fun stages() = assertEquals(
        listOf(0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5), listOf(0, 1, 3, 4, 8, 9, 15, 16, 25, 26, 400).map(::jarStage),
    )

    /** Written down, so a later change of the sum can't quietly give everyone's jars new ribbons. */
    @Test
    fun aJarKeepsItsLook() {
        assertEquals(jarLook("3f1c"), jarLook("3f1c"))
        assertTrue((0..400).map { jarLook("jar-$it") }.toSet().size == Ribbon.entries.size * Charm.entries.size)
        assertEquals(LOOK_OF_ABC, jarLook("abc"))
    }

    @Test
    fun aListAnOlderVersionSavedCountsWhoAdded() = assertEquals(1, jar(Visibility.Duo, null).memoriesInside(now))

    @Test
    fun anOpenedJarShowsWhatThereIsToRead() {
        val opened = jar(Visibility.Duo, 1).copy(openedAt = now, openedCount = 9)
        assertEquals(9, opened.memoriesInside(now))
        assertEquals(1, opened.memoriesInside(now + 8.days)) // its week is over: the ones sealed since
    }

    private companion object { val LOOK_OF_ABC = JarLook(Ribbon.Gold, Charm.Moon) }
}
