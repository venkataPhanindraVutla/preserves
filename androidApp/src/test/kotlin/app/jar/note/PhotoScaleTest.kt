package app.jar.note

import org.junit.Test
import kotlin.test.assertEquals

class PhotoScaleTest {
    @Test
    fun longestEdge2048() {
        assertEquals(2048 to 1536, scaledSize(4000, 3000))
        assertEquals(1536 to 2048, scaledSize(3000, 4000))
    }

    @Test
    fun smallPhotosAreLeftAlone() {
        assertEquals(800 to 600, scaledSize(800, 600))
    }
}
