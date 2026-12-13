package app.jar

import kotlin.test.Test
import kotlin.test.assertTrue

class SmokeTest {
    @Test
    fun greetingMentionsPlatform() {
        assertTrue(Greeting().greet().contains(getPlatform().name))
    }
}
