package app.pantri.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePlaceTest {
    @Test
    fun homeIsWithinTheRadius() {
        assertTrue(HomePlace.isHome(0f, 20f))
        assertTrue(HomePlace.isHome(150f, 20f))
        assertFalse(HomePlace.isHome(151f, 20f))
    }

    @Test
    fun aVagueFixDoesNotCount() {
        assertTrue(HomePlace.isHome(10f, 150f))
        assertFalse(HomePlace.isHome(10f, 2_000f)) // "approximate" location
    }
}
