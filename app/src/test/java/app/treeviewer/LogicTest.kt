package app.treeviewer

import app.treeviewer.LogPolicy.Reason
import app.treeviewer.work.Eta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reine Logik ohne Android: Protokoll-Regeln, Restzeit, Zeitformat. */
class LogicTest {
    private val h = 60L * 60 * 1000
    private val install = 1_700_000_000_000

    private fun st(sinceInstall: Long, sinceStart: Long, minutes: Int = 1, permanent: Boolean = false, manual: Boolean = false) =
        LogPolicy.status(install + sinceInstall, install, sinceStart, minutes, permanent, manual)

    @Test fun firstInstallWindow() {
        assertEquals(Reason.FIRST_INSTALL, st(0, 10 * 60_000).reason)
        assertEquals(Reason.FIRST_INSTALL, st(23 * h, 5 * 60_000).reason)
        assertEquals(h, st(23 * h, 0).remainingMs)
    }

    @Test fun afterTwentyFourHoursOnlyFirstMinute() {
        assertEquals(Reason.AFTER_START, st(25 * h, 30_000).reason)
        assertEquals(30_000L, st(25 * h, 30_000).remainingMs)
        assertEquals(Reason.OFF, st(25 * h, 61_000).reason)
    }

    @Test fun configurableMinutesAndPermanent() {
        assertEquals(Reason.AFTER_START, st(48 * h, 9 * 60_000, minutes = 10).reason)
        assertEquals(Reason.OFF, st(48 * h, 11 * 60_000, minutes = 10).reason)
        assertEquals(Reason.OFF, st(48 * h, 0, minutes = 0).reason)
        assertEquals(Reason.PERMANENT, st(48 * h, 99 * h, minutes = 0, permanent = true).reason)
        assertNull(st(48 * h, 99 * h, permanent = true).remainingMs)
    }

    @Test fun manualWins() {
        assertEquals(Reason.MANUAL, st(48 * h, 99 * h, minutes = 0, manual = true).reason)
        assertTrue(st(48 * h, 99 * h, minutes = 0, manual = true).active)
    }

    @Test fun parseMinutes() {
        assertEquals(1, LogPolicy.parseMinutes(null))
        assertEquals(1, LogPolicy.parseMinutes("abc"))
        assertEquals(0, LogPolicy.parseMinutes(" 0 "))
        assertEquals(LogPolicy.MAX_MINUTES, LogPolicy.parseMinutes("99999999"))
        assertEquals(0, LogPolicy.parseMinutes("-5"))
    }

    @Test fun etaNeedsDataThenEstimates() {
        val e = Eta()
        assertNull(e.update(500, 0.5))          // zu früh
        assertNull(e.update(5_000, 0.005))      // zu wenig Fortschritt
        assertEquals(10_000L, e.update(10_000, 0.5))
        val next = e.update(15_000, 0.75)!!     // roh 5 000, geglättet
        assertTrue(next in 5_000..10_000)
        assertEquals(0L, e.update(20_000, 1.0))
    }

    @Test fun clockFormat() {
        assertEquals("0:00", Fmt.clock(0))
        assertEquals("0:42", Fmt.clock(42_000))
        assertEquals("12:05", Fmt.clock(725_000))
        assertEquals("1:02:33", Fmt.clock(3_753_000))
    }
}
