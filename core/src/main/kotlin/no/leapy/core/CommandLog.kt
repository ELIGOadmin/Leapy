package no.leapy.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short in-memory log of what the app sent to the car and what Leapmotor answered, so that a
 * command that "does nothing" can be diagnosed from the phone. Holds no PIN, password or token.
 */
object CommandLog {
    private const val MAX = 200
    private val lines = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    @Synchronized
    fun add(text: String) {
        lines.addLast("${fmt.format(Date())} $text")
        while (lines.size > MAX) lines.removeFirst()
    }

    @Synchronized
    fun text(): String = lines.joinToString("\n")

    @Synchronized
    fun clear() = lines.clear()
}
