package org.avmedia.gshockGoogleSync.h5600

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class HealthConnectBridgeTest {
    private fun frame(vararg records: Pair<Int, Int>): ByteArray {
        val body = records.flatMap { (bpm, rel) -> listOf(bpm.toByte(), rel.toByte(), 0, 0) }.toByteArray()
        return byteArrayOf(0x52, body.size.toByte(), 0, 0, 0) + body
    }

    private fun minute(t: LocalDateTime) = t.toEpochSecond(ZoneOffset.UTC) / 60

    @Test
    fun heartRateRecordsGoBackTwoMinutesEachFromTheRoundedHeaderTime() {
        val header = LocalDateTime.of(2026, 12, 7, 14, 43, 20)
        val slots = HealthConnectBridge.heartRateSlots(frame(70 to 100, 0xFF to 254, 65 to 75), header)
        // newest first: 14:42, (14:40 no data), 14:38
        assertEquals(
            mapOf(minute(LocalDateTime.of(2026, 12, 7, 14, 42)) to 70, minute(LocalDateTime.of(2026, 12, 7, 14, 38)) to 65),
            slots,
        )
    }

    @Test
    fun noFrameNoSlots() {
        assertEquals(emptyMap<Long, Int>(), HealthConnectBridge.heartRateSlots(null, LocalDateTime.now()))
    }
}
