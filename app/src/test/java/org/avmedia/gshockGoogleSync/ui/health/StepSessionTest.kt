package org.avmedia.gshockGoogleSync.ui.health

import CachedIO
import java.io.File
import org.avmedia.gshockapi.model.StepCounterData
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The steps of the watches that count them (the ABL-100) are kept in [CachedIO] for the connection: the screen shows them at
 * once, and a read that fails or comes back empty never replaces them.
 */
class StepSessionTest {
    private fun steps(n: Int) = StepCounterData.unavailable().copy(currentDaySteps = n)

    @After fun reset() = CachedIO.clearCache()

    @Test fun aReadWithStepsIsTheConnectionsData() {
        assertNull(StepSession.data)
        val read = steps(4200)
        StepSession.store(read)
        assertSame(read, StepSession.data)
        assertSame("kept by the library's cache", read, CachedIO.getOrNull<StepCounterData>("STEP_COUNTER"))
    }

    @Test fun aReadWithoutStepsNeverReplacesTheLastGoodOne() {
        val good = steps(4200)
        StepSession.store(good)
        StepSession.store(StepCounterData.unavailable())
        assertSame(good, StepSession.data)
    }

    @Test fun anEmptyReadIsNotKept() {
        StepSession.store(StepCounterData.unavailable())
        assertNull(StepSession.data)
    }

    @Test fun aNewConnectionClearsIt() {
        StepSession.store(steps(100))
        CachedIO.clearCache() // what the library does when a connection is set up
        assertNull(StepSession.data)
    }

}
