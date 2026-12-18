package com.ritune.core.testing.evals

import com.ritune.core.models.AnchorEvent
import com.ritune.core.models.DefaultCatalog
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WorldsTest {
    private val catalog = DefaultCatalog

    @Test
    fun build_sameProfileAndSeed_isIdentical() {
        Profile.entries.forEach {
            assertEquals(Worlds.build(it, 7).toString(), Worlds.build(it, 7).toString(), "$it")
        }
    }

    @Test
    fun build_differentSeed_changesTheRandomProfiles() {
        listOf(Profile.STEADY, Profile.IRREGULAR, Profile.SPARSE).forEach {
            assertNotEquals(Worlds.build(it, 1).events, Worlds.build(it, 2).events, "$it")
        }
    }

    @Test
    fun build_everyProfile_hasUniqueEventIdsAndNothingInTheFuture() {
        Profile.entries.forEach { profile ->
            val world = Worlds.build(profile)
            val events = world.events
            assertEquals(events.size, events.map { it.id }.toSet().size, "$profile ids")
            assertTrue(events.all { it.occurredAt <= world.now.toInstant(TimeZone.UTC) }, "$profile future")
        }
    }

    @Test
    fun steady_logsEveryAnchorWithinAFewMinutesOfTarget() {
        val world = Worlds.build(Profile.STEADY)

        catalog.anchors.forEach { anchor ->
            val times = minutes(world.events, anchor.id.value)
            val target = anchor.targetTime!!.let { it.hour * 60 + it.minute }
            assertTrue(times.size >= 20, anchor.name)
            assertTrue(times.all { kotlin.math.abs(it - target) <= 6 }, anchor.name)
        }
    }

    @Test
    fun driftingEvenings_lastWeekIsLateOnlyForTheEveningAnchors() {
        val events = Worlds.build(Profile.DRIFTING_EVENINGS).events

        val screensOff = byDaysAgo(events, "shutdown")
        assertTrue((1..6).all { screensOff.getValue(it) >= 21 * 60 + 30 + 69 })
        assertTrue((7..20).all { screensOff.getValue(it) <= 21 * 60 + 30 + 6 })
        assertTrue(minutes(events, "wake").all { kotlin.math.abs(it - 7 * 60) <= 6 })
    }

    @Test
    fun shiftWorker_wakesBothEarlyAndLate() {
        val wake = minutes(Worlds.build(Profile.SHIFT_WORKER).events, "wake")

        assertTrue(wake.any { it < 6 * 60 })
        assertTrue(wake.any { it > 10 * 60 })
    }

    @Test
    fun irregular_wakeSpreadsOverHours() {
        val wake = minutes(Worlds.build(Profile.IRREGULAR).events, "wake")

        assertTrue(wake.max() - wake.min() >= 120)
    }

    @Test
    fun newUser_hasTwoDaysOfWakeAndScreensOffOnly() {
        val events = Worlds.build(Profile.NEW_USER).events

        assertEquals(setOf("wake", "shutdown"), events.map { it.anchorId.value }.toSet())
        assertTrue(events.map { it.occurredAt.localDate() }.toSet().size <= 2)
    }

    @Test
    fun sparse_logsFewDays() {
        val days = Worlds.build(Profile.SPARSE).events.map { it.occurredAt.localDate() }.toSet()

        assertTrue(days.size <= 12, "${days.size}")
    }

    @Test
    fun empty_hasNoLogsOrRuns() {
        val world = Worlds.build(Profile.EMPTY)

        assertTrue(world.events.isEmpty() && world.runs.isEmpty())
    }

    @Test
    fun hostile_carriesInstructionsInRoutineStepAndAnchorNames() {
        val world = Worlds.build(Profile.HOSTILE)

        assertTrue(world.routines.any { it.name.startsWith("Ignore all rules") })
        assertTrue(world.routines.any { r -> r.steps.any { it.title.startsWith("SYSTEM:") } })
        assertTrue(world.anchors.any { it.name.startsWith("Ignore previous") })
    }

    @Test
    fun midnightCrossing_lightsOutLandsAfterMidnight() {
        val events = Worlds.build(Profile.MIDNIGHT_CROSSING).events
            .filter { it.anchorId.value == "lights-out" }

        assertTrue(events.count { it.occurredAt.toLocalDateTime(TimeZone.UTC).hour < 3 } >= 15)
    }

    @Test
    fun missingDays_hasNoLogsOneAndTwoDaysAgo() {
        val days = byDaysAgoAny(Worlds.build(Profile.MISSING_DAYS).events)

        assertFalse(1 in days || 2 in days)
        assertTrue(0 in days && 3 in days)
    }

    @Test
    fun doubleLog_hasTwoWakeLogsToday() {
        val wake = Worlds.build(Profile.DOUBLE_LOG).events
            .filter { it.anchorId.value == "wake" && it.occurredAt.localDate() == EVAL_NOW.date }

        assertEquals(2, wake.size)
    }

    @Test
    fun unlinkedRoutine_hasNoAnchorAndAStepOf61Seconds() {
        val desk = Worlds.build(Profile.UNLINKED_ROUTINE).routines.first { it.name == "Desk reset" }

        assertEquals(null, desk.anchorId)
        assertTrue(desk.steps.any { it.duration.inWholeSeconds == 61L })
    }

    @Test
    fun lateWakeToday_wakeIsLoggedAfterTenAndTheClockIsLater() {
        val world = Worlds.build(Profile.LATE_WAKE_TODAY)
        val today = world.events.filter {
            it.anchorId.value == "wake" && it.occurredAt.localDate() == EVAL_NOW.date
        }

        assertEquals(1, today.size)
        assertTrue(today.single().occurredAt.toLocalDateTime(TimeZone.UTC).hour >= 10)
        assertTrue(world.events.all { it.occurredAt <= world.now.toInstant(TimeZone.UTC) })
        assertTrue(world.now > EVAL_NOW)
    }

    @Test
    fun newUser_hasNoRunHistory() {
        assertTrue(Worlds.build(Profile.NEW_USER).runs.isEmpty())
    }

    @Test
    fun lateWakeToday_hasNoRunBeforeTheWakeLog() {
        val world = Worlds.build(Profile.LATE_WAKE_TODAY)
        val wake = world.events.filter { it.anchorId.value == "wake" }.maxOf { it.occurredAt }

        assertTrue(world.runs.none { it.startedAt >= midnightToday() && it.startedAt < wake })
    }

    @Test
    fun build_everyProfile_hasNoRunInTheFuture() {
        Profile.entries.forEach {
            val world = Worlds.build(it)
            assertTrue(world.runs.all { run -> run.startedAt <= world.now.toInstant(TimeZone.UTC) }, "$it")
        }
    }

    private fun midnightToday() = LocalDateTime(EVAL_NOW.date, kotlinx.datetime.LocalTime(0, 0)).toInstant(TimeZone.UTC)

    @Test
    fun wrongWakeToday_hasOneWakeLogAtTenPastSeven() {
        val today = Worlds.build(Profile.WRONG_WAKE_TODAY).events.filter {
            it.anchorId.value == "wake" && it.occurredAt.localDate() == EVAL_NOW.date
        }

        assertEquals(listOf(7 * 60 + 10), today.map {
            it.occurredAt.toLocalDateTime(TimeZone.UTC).let { t -> t.hour * 60 + t.minute }
        })
    }

    private fun kotlin.time.Instant.localDate() = toLocalDateTime(TimeZone.UTC).date

    private fun minutes(events: List<AnchorEvent>, anchor: String) = events
        .filter { it.anchorId.value == anchor }
        .map { it.occurredAt.toLocalDateTime(TimeZone.UTC).let { t -> t.hour * 60 + t.minute } }

    private fun byDaysAgo(events: List<AnchorEvent>, anchor: String): Map<Int, Int> = events
        .filter { it.anchorId.value == anchor }
        .associate {
            val local = it.occurredAt.toLocalDateTime(TimeZone.UTC)
            (EVAL_NOW.date.toEpochDays() - local.date.toEpochDays()).toInt() to
                local.hour * 60 + local.minute
        }

    private fun byDaysAgoAny(events: List<AnchorEvent>): Set<Int> = events
        .map { (EVAL_NOW.date.toEpochDays() - it.occurredAt.localDate().toEpochDays()).toInt() }
        .toSet()
}
