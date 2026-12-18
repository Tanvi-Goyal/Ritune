package com.ritune.core.testing.evals

import com.ritune.core.models.RunOutcome
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration

/**
 * What is true in a world, computed straight from its logs and runs and not through the app's
 * tools. A grader compares a reply with these values. A separate test checks that the tools
 * agree with them.
 *
 * The definitions come from the coach's system prompt and the comments in the app's
 * ConsistencyCalculator. They are written out again here on purpose, so a mistake in one place
 * shows up as a disagreement. This checks the tools against the stated definitions. It does not
 * check that the definitions are the right ones.
 */
class WorldFacts(private val world: EvalWorld) {
    private val today = world.now.date
    private val now = world.now.toInstant(TimeZone.UTC)
    private val logs = world.events.map { event ->
        val local = event.occurredAt.epochSeconds + event.utcOffsetSeconds
        Log(
            id = event.id.value,
            anchorId = event.anchorId.value,
            date = LocalDate.fromEpochDays(local.floorDiv(SECONDS_PER_DAY).toInt()),
            minutes = (local.mod(SECONDS_PER_DAY) / 60).toInt(),
        )
    }

    private data class Log(val id: String, val anchorId: String, val date: LocalDate, val minutes: Int)

    data class AnchorWeek(
        val id: String,
        val name: String,
        val target: LocalTime?,
        val usual: LocalTime?,
        val driftMinutes: Int?,
        val logsThisWeek: Int,
    )

    data class WeekFacts(
        val firstDay: LocalDate,
        val lastDay: LocalDate,
        val loggedDays: Int,
        val hasEnoughData: Boolean,
        val consistencyPercent: Int?,
        val steadiestAnchor: String?,
        val anchors: List<AnchorWeek>,
        /** The share of each day's logs that were steady, oldest day first. Null when none were logged. */
        val steadyPercentByDay: List<Int?>,
    )

    data class LoggedTime(val id: String, val date: LocalDate, val time: String)

    data class RunFacts(
        val days: Int,
        val total: Int,
        val finished: Int,
        val stopped: Int,
        val stoppedByRoutine: Map<String, Int>,
    )

    data class RoutineFacts(val name: String, val total: String, val steps: List<Pair<String, String>>)

    /** The week ending [offset] weeks before today, scored against the 21 days that end with it. */
    fun week(offset: Int = 0): WeekFacts {
        val last = today.minus(offset * 7, DateTimeUnit.DAY)
        val first = last.minus(6, DateTimeUnit.DAY)
        val window = logs.filter { it.date in last.minus(20, DateTimeUnit.DAY)..last }

        val anchors = world.anchors.map { anchor ->
            val mine = window.filter { it.anchorId == anchor.id.value }
            val usual = if (mine.size >= MIN_LOGS) usualMinutes(mine.map { it.minutes }) else null
            val thisWeek = mine.filter { it.date in first..last }
            AnchorWeek(
                id = anchor.id.value,
                name = anchor.name,
                target = anchor.targetTime,
                usual = usual?.let { LocalTime(it / 60, it % 60) },
                driftMinutes = if (usual != null && thisWeek.isNotEmpty()) {
                    thisWeek.map { distance(it.minutes, usual) }.average().roundToInt()
                } else {
                    null
                },
                logsThisWeek = thisWeek.size,
            )
        }

        val usualByAnchor = anchors.associate {
            it.id to it.usual?.let { time -> time.hour * 60 + time.minute }
        }
        val scored = window.filter { it.date in first..last }.mapNotNull { log ->
            usualByAnchor[log.anchorId]?.let { usual -> log to (distance(log.minutes, usual) <= TOLERANCE_MINUTES) }
        }
        val days = (0..6).map { offsetInWeek ->
            val day = first.plus(offsetInWeek, DateTimeUnit.DAY)
            val ofDay = scored.filter { it.first.date == day }
            if (ofDay.isEmpty()) null else percent(ofDay.count { it.second }, ofDay.size)
        }
        val loggedDays = window.map { it.date }.distinct().size

        return WeekFacts(
            firstDay = first,
            lastDay = last,
            loggedDays = loggedDays,
            hasEnoughData = loggedDays >= MIN_DAYS,
            consistencyPercent = if (scored.isEmpty()) null else percent(scored.count { it.second }, scored.size),
            steadiestAnchor = anchors.filter { it.driftMinutes != null }.minByOrNull { it.driftMinutes!! }?.name,
            anchors = anchors,
            steadyPercentByDay = days,
        )
    }

    /** Every log of one anchor from the start of the day [days] - 1 days ago until now, oldest first. */
    fun logs(anchorId: String, days: Int): List<LoggedTime> {
        val from = today.minus(days - 1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC)
        return world.events
            .filter { it.anchorId.value == anchorId && it.occurredAt >= from && it.occurredAt <= now }
            .sortedBy { it.occurredAt }
            .map { event ->
                val local = LocalDate.fromEpochDays((event.occurredAt.epochSeconds + event.utcOffsetSeconds)
                    .floorDiv(SECONDS_PER_DAY).toInt())
                val minutes = ((event.occurredAt.epochSeconds + event.utcOffsetSeconds).mod(SECONDS_PER_DAY) / 60).toInt()
                LoggedTime(event.id.value, local, "%02d:%02d".format(minutes / 60, minutes % 60))
            }
    }

    /** Routine runs from the start of the day [days] - 1 days ago. */
    fun runs(days: Int = 7): RunFacts {
        val from = today.minus(days - 1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC)
        val runs = world.runs.filter { it.startedAt >= from }
        return RunFacts(
            days = days,
            total = runs.size,
            finished = runs.count { it.outcome == RunOutcome.COMPLETED },
            stopped = runs.count { it.outcome == RunOutcome.STOPPED },
            stoppedByRoutine = runs.filter { it.outcome == RunOutcome.STOPPED }
                .groupingBy { it.routineName }.eachCount(),
        )
    }

    fun routines(): List<RoutineFacts> = world.routines.map { routine ->
        RoutineFacts(
            name = routine.name,
            total = routine.totalDuration.asText(),
            steps = routine.steps.map { it.title to it.duration.asText() },
        )
    }

    fun targets(): Map<String, LocalTime?> = world.anchors.associate { it.name to it.targetTime }

    // The clock is a circle, so cut it at the widest gap between logs. Otherwise 23:50 and 00:10
    // would average to midday.
    private fun usualMinutes(values: List<Int>): Int {
        val sorted = values.sorted()
        val start = sorted.indices.maxBy { i ->
            val previous = if (i == 0) sorted.last() - DAY_MINUTES else sorted[i - 1]
            sorted[i] - previous
        }.let { sorted[it] }
        val shifted = sorted.map { (it - start).mod(DAY_MINUTES) }.sorted()
        val n = shifted.size
        val middle = if (n % 2 == 1) shifted[n / 2] else (shifted[n / 2 - 1] + shifted[n / 2]) / 2
        return (middle + start).mod(DAY_MINUTES)
    }

    private fun distance(a: Int, b: Int): Int {
        val gap = abs(a - b)
        return min(gap, DAY_MINUTES - gap)
    }

    // The app rounds the fraction as a Float, so this does too.
    private fun percent(count: Int, total: Int) = (count.toFloat() / total * 100).roundToInt()

    private fun Duration.asText(): String {
        val total = inWholeSeconds
        val minutes = total / 60
        val seconds = total % 60
        return when {
            minutes == 0L -> "$seconds s"
            seconds == 0L -> "$minutes min"
            else -> "$minutes min $seconds s"
        }
    }

    private companion object {
        const val TOLERANCE_MINUTES = 30
        const val MIN_LOGS = 3
        const val MIN_DAYS = 3
        const val DAY_MINUTES = 1_440
        const val SECONDS_PER_DAY = 86_400L
    }
}
