package no.leapy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DoorWatchTest {
    private val min = 60_000L

    @Test fun warnsOnceAfterFifteenMinutes() {
        val w = DoorWatch()
        assertEquals(DoorWatch.Result(emptyList(), 15 * min), w.update(0, listOf("Førerdør"), false))
        assertEquals(5 * min, w.update(10 * min, listOf("Førerdør"), false).recheckInMillis)
        assertEquals(listOf("Førerdør"), w.update(15 * min, listOf("Førerdør"), false).warnNow)
        assertEquals(DoorWatch.Result(emptyList(), null), w.update(30 * min, listOf("Førerdør"), false))
    }

    @Test fun closingResetsTheClock() {
        val w = DoorWatch()
        w.update(0, listOf("Førerdør"), false)
        w.update(10 * min, emptyList(), false)
        w.update(12 * min, listOf("Førerdør"), false)
        assertEquals(emptyList(), w.update(20 * min, listOf("Førerdør"), false).warnNow)
        assertEquals(listOf("Førerdør"), w.update(27 * min, listOf("Førerdør"), false).warnNow)
    }

    @Test fun noWarningWhileDriving() {
        val w = DoorWatch()
        w.update(0, listOf("Bagasjerom"), false)
        val r = w.update(20 * min, listOf("Bagasjerom"), true)
        assertEquals(emptyList(), r.warnNow); assertNull(r.recheckInMillis)
    }

    @Test fun describesSeveralDoors() {
        assertEquals("Førerdør", DoorWatch.describe(listOf("Førerdør")))
        assertEquals("Førerdør, bakdør høyre og bagasjerom", DoorWatch.describe(listOf("Førerdør", "Bakdør høyre", "Bagasjerom")))
    }
}
