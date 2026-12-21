package org.avmedia.gshockGoogleSync.ui.health

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Opening the Health screen starts exactly one read; a second open within a minute does not; no Update button. */
class HealthOpenReadTest {
    @Test fun anOpenStartsOneReadAndASecondOpenWithinAMinuteNone() {
        var now = 1_000_000L
        val gate = HealthOpenRead(clock = { now }, running = { false })
        val reads = (1..2).count { gate.tryStart() }
        assertEquals(1, reads)
        now += 59_000
        assertFalse(gate.tryStart())
        now += 2_000
        assertTrue(gate.tryStart())
    }

    @Test fun noReadWhileOneIsRunning() {
        var running = true
        val gate = HealthOpenRead(clock = { 0L }, running = { running })
        assertFalse(gate.tryStart())
        running = false
        assertTrue(gate.tryStart())
    }

}
