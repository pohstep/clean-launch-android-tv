package app.cleanlaunch.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ResumeIdleTest {
    private val idleMinutes = 2
    private val minuteMs = 60_000L

    private fun dims(idle: Int, nowMs: Long, lastInputMs: Long): Boolean =
        idle > 0 && nowMs - lastInputMs >= idle * minuteMs

    private fun source(name: String): String {
        val candidates = listOf(
            File("src/main/java/app/cleanlaunch/tv/" + name),
            File("app/src/main/java/app/cleanlaunch/tv/" + name),
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun resumeAfterIdlePeriodDoesNotDimWhenInputIsNotedFirst() {
        val gate = ForegroundTickGate(initialForeground = true)
        val leftAt = 1_000L
        val returnedAt = leftAt + 5 * minuteMs
        var lastInputMs = leftAt

        assertFalse(gate.onForegroundChanged(false))
        assertFalse(gate.shouldTick())

        assertTrue(dims(idleMinutes, returnedAt, lastInputMs))

        lastInputMs = returnedAt
        val catchUp = gate.onForegroundChanged(true)
        assertTrue(catchUp)
        assertFalse(dims(idleMinutes, returnedAt, lastInputMs))
        assertFalse(dims(idleMinutes, returnedAt + 1_000L, lastInputMs))
        assertTrue(dims(idleMinutes, returnedAt + idleMinutes * minuteMs, lastInputMs))
    }

    @Test
    fun resumePathNotesInputBeforeCatchUpTick() {
        val vm = source("EveningViewModel.kt")
        val setForeground = vm.substring(vm.indexOf("fun setForeground(on: Boolean)"))
            .let { it.substring(0, it.indexOf("\n    }")) }
        val note = setForeground.indexOf("if (on) noteInput()")
        val tick = setForeground.indexOf("tick()")
        assertTrue(note >= 0)
        assertTrue(tick > note)

        val activity = source("MainActivity.kt")
        val resume = activity.substring(activity.indexOf("override fun onResume()"))
            .let { it.substring(0, it.indexOf("\n    }")) }
        val resumeNote = resume.indexOf("model.noteInput()")
        val resumeForeground = resume.indexOf("model.setForeground(true)")
        assertTrue(resumeNote >= 0)
        assertTrue(resumeForeground > resumeNote)
        assertEquals(1, Regex("model\\.noteInput\\(\\)").findAll(resume).count())
    }
}
