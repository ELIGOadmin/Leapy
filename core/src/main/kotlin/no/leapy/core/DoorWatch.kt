package no.leapy.core

/**
 * Keeps track of how long each door has been open, across status checks, and says when to warn.
 * The phone only sees snapshots, so "open since" is the first check that saw the door open.
 */
class DoorWatch(
    /** Door name -> when it was first seen open (millis). */
    val openSince: MutableMap<String, Long> = mutableMapOf(),
    /** Doors already warned about in this opening. */
    val warned: MutableSet<String> = mutableSetOf(),
    private val limitMillis: Long = LIMIT_MILLIS,
) {
    data class Result(
        /** Doors to warn about now (empty if none). */
        val warnNow: List<String>,
        /** When the next check should be, or null if no door is waiting to be warned about. */
        val recheckInMillis: Long?,
    )

    fun update(now: Long, openDoors: List<String>, driving: Boolean): Result {
        openSince.keys.retainAll(openDoors.toSet())
        warned.retainAll(openDoors.toSet())
        openDoors.forEach { openSince.putIfAbsent(it, now) }
        if (driving) return Result(emptyList(), null)

        val due = openDoors.filter { it !in warned && now - openSince.getValue(it) >= limitMillis }
        warned += due
        val next = openDoors.filter { it !in warned }.minOfOrNull { openSince.getValue(it) + limitMillis - now }
        return Result(due, next?.coerceAtLeast(60_000))
    }

    companion object {
        const val LIMIT_MILLIS = 15 * 60_000L

        /** "Førerdør", "Førerdør og bagasjerom", "Førerdør, bakdør høyre og bagasjerom". */
        fun describe(doors: List<String>): String {
            val names = doors.mapIndexed { i, d -> if (i == 0) d else d.replaceFirstChar(Char::lowercase) }
            return if (names.size <= 1) names.joinToString() else names.dropLast(1).joinToString(", ") + " og " + names.last()
        }
    }
}
