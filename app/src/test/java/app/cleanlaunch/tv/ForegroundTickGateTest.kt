package app.cleanlaunch.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundTickGateTest {
    @Test
    fun tickRunsInForegroundAndSkipsInBackgroundWithResumeCatchUp() {
        val gate = ForegroundTickGate(initialForeground = true)
        var ticks = 0

        if (gate.shouldTick()) ticks += 1
        assertEquals(1, ticks)
        assertEquals(0, gate.skippedTicks)

        assertFalse(gate.onForegroundChanged(false))
        repeat(5) {
            if (gate.shouldTick()) ticks += 1
        }
        assertEquals(1, ticks)
        assertEquals(5, gate.skippedTicks)

        assertFalse(gate.onForegroundChanged(false))

        val catchUp = gate.onForegroundChanged(true)
        assertTrue(catchUp)
        if (catchUp) ticks += 1
        assertEquals(2, ticks)
        assertEquals(0, gate.skippedTicks)

        assertFalse(gate.onForegroundChanged(true))
        if (gate.shouldTick()) ticks += 1
        assertEquals(3, ticks)
    }
}
