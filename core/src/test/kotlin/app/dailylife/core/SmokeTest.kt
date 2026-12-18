package app.dailylife.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SmokeTest {
    @Test
    fun coreVersionIsSet() {
        assertEquals("0.1.0", CORE_VERSION)
    }
}
