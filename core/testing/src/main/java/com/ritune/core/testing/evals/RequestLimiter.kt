package com.ritune.core.testing.evals

import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.time.Clock
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** The free tier allows 15 requests a minute and 500 a day. These leave a margin below both. */
class RequestLimiter(
    private val state: File,
    private val perMinute: Int = 12,
    private val perDay: Int = 450,
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    private val today: () -> LocalDate = ::quotaDay,
) {
    private val recent = ArrayDeque<ComparableTimeMark>()

    fun remainingToday(): Int = perDay - used()

    /** Waits for a free slot, counts the request and returns how long it waited. */
    suspend fun acquire(): Duration {
        val asked = timeSource.markNow()
        if (recent.size == perMinute) {
            val free = recent.first() + 1.minutes
            delay(free - timeSource.markNow())
            recent.removeFirst()
        }
        recent.addLast(timeSource.markNow())
        state.parentFile?.mkdirs()
        state.writeText(
            Json.encodeToString(
                DayCount(today().toString(), used() + 1)
            )
        )
        return timeSource.markNow() - asked
    }

    private fun used(): Int {
        if (!state.exists()) return 0
        val saved = runCatching {
            Json.decodeFromString<DayCount>(state.readText())
        }.getOrNull()
        return saved?.takeIf { it.date == today().toString() }?.used ?: 0
    }

    @Serializable
    private data class DayCount(val date: String, val used: Int)
}

/** The daily quota resets at midnight Pacific time. */
private fun quotaDay(): LocalDate =
    Clock.System.now().toLocalDateTime(TimeZone.of("America/Los_Angeles")).date
