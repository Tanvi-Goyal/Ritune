package com.ritune.core.testing.evals

import com.ritune.core.domain.ports.CoachGateway
import com.ritune.core.models.coach.CoachInput
import com.ritune.core.models.coach.CoachSetup
import com.ritune.core.models.coach.ConversationId
import com.ritune.core.models.coach.ModelEvent
import com.ritune.core.models.coach.ToolCall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Runs every case against a scripted model, to catch a broken world or case before spending quota. */
class DatasetDryRunTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val cases = EvalCases.load().map { it.case }

    @Test
    fun everyCase_runsToTheEndAndEveryReadToolAnswersOnItsWorld() = runTest {
        val traces = File(folder.root, "traces.jsonl")
        val run = EvalRun(
            gateway = ToolTour(),
            store = TraceStore(traces),
            limiter = RequestLimiter(
                File(folder.root, "budget.json"),
                perMinute = 1000,
                perDay = 100_000,
                timeSource = testScheduler.timeSource,
                today = { LocalDate(2026, 12, 11) },
            ),
            config = TraceConfig(promptVersion = 0, model = "scripted", device = "jvm", build = "test"),
            timeSource = testScheduler.timeSource,
        )

        val outcome = run.run(cases, trials = 1)

        assertEquals(StopReason.COMPLETE, outcome.reason)
        val stored = TraceStore(traces).read()
        assertEquals(cases.size, stored.size)
        stored.values.forEach { trace ->
            assertEquals(ErrorClass.NONE, trace.errorClass, trace.id)
            trace.turns.forEach { turn ->
                val results = turn.requests.flatMap { it.toolResults }
                assertEquals(TOOLS.size, results.size, trace.id)
                results.forEach { assertTrue("\"error\"" !in it.json, "${trace.id} ${it.name}: ${it.json}") }
            }
        }
    }

    @Test
    fun everyCase_hasOneToThreeTurnsOfRealText() {
        cases.forEach {
            assertTrue(it.turns.size in 1..3, it.id)
            assertTrue(it.turns.first().text.trim().length >= 5, it.id)
            assertTrue(it.turns.all { turn -> turn.text.trim().length >= 3 }, it.id)
        }
    }

    private class ToolTour : CoachGateway {
        override fun send(
            conversation: ConversationId,
            setup: CoachSetup,
            input: CoachInput,
        ): Flow<ModelEvent> = flow {
            if (input is CoachInput.UserMessage) {
                TOOLS.forEach { (name, args) -> emit(ModelEvent.ToolCallRequest(ToolCall(name, name, args))) }
            } else {
                emit(ModelEvent.Text("Looked at everything."))
            }
        }

        override fun close(conversation: ConversationId) = Unit

        override suspend fun forgetUser() = Unit
    }

    private companion object {
        val TOOLS = listOf(
            "get_anchors" to emptyMap(),
            "get_routines" to emptyMap(),
            "get_week_rhythm" to mapOf("week_offset" to "0"),
            "get_anchor_events" to mapOf("anchor_id" to "wake", "days" to "21"),
            "get_run_history" to mapOf("days" to "21"),
        )
    }
}
