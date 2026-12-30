package com.ritune.core.testing.evals

import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.Test
import kotlin.test.assertEquals

class RequestLimiterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var day = LocalDate(2026, 12, 11)

    @Test
    fun acquire_overPerMinuteLimit_waitsForTheWindow() = runTest {
        val limiter = RequestLimiter(
            folder.newFile(), perMinute = 2, timeSource = testScheduler.timeSource, today = { day },
        )

        repeat(2) { limiter.acquire() }
        assertEquals(0, currentTime)
        limiter.acquire()
        assertEquals(60_000, currentTime)
    }

    @Test
    fun remainingToday_isKeptAcrossRunsAndResetsNextDay() = runTest {
        val state = folder.newFile()
        RequestLimiter(state, perDay = 10, today = { day }).acquire()

        val restarted = RequestLimiter(state, perDay = 10, today = { day })
        assertEquals(9, restarted.remainingToday())
        day = LocalDate(2026, 12, 12)
        assertEquals(10, restarted.remainingToday())
    }
}
