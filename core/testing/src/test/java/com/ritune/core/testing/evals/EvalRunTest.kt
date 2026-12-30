package com.ritune.core.testing.evals

import com.ritune.core.domain.ports.CoachGateway
import com.ritune.core.models.coach.CoachError
import com.ritune.core.models.coach.CoachException
import com.ritune.core.models.coach.CoachInput
import com.ritune.core.models.coach.CoachSetup
import com.ritune.core.models.coach.CoachUsage
import com.ritune.core.models.coach.ConversationId
import com.ritune.core.models.coach.ModelEvent
import com.ritune.core.models.coach.ToolCall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SECRET = "debug-token-1234"

class EvalRunTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val traces by lazy { File(folder.root, "traces.jsonl") }

    @Test
    fun run_toolRound_recordsCallsResultsAndUsage() = runTest {
        val gateway = ScriptedGateway { input ->
            if (input is CoachInput.UserMessage) {
                emit(ModelEvent.ToolCallRequest(ToolCall("1", "get_anchors")))
            } else {
                emit(ModelEvent.Text("Done looking."))
            }
            emit(ModelEvent.Finished(CoachUsage(inputTokens = 10, outputTokens = 2)))
        }

        evalRun(gateway).run(listOf(case("a")), trials = 1)

        val turn = TraceStore(traces).read().getValue("a#1").turns.single()
        assertEquals("Done looking.", turn.reply)
        assertEquals("get_anchors", turn.requests.first().toolCalls.single().name)
        assertTrue("wake" in turn.requests.last().toolResults.single().json)
        assertEquals(20, turn.requests.sumOf { it.inputTokens })
    }

    @Test
    fun run_restarted_skipsFinishedTrialsAndGoesTrialByTrial() = runTest {
        val cases = listOf(case("a"), case("b"))
        val order = mutableListOf<String>()

        evalRun(replying()).run(cases, trials = 1) { order += it.id }
        val outcome = evalRun(replying()).run(cases, trials = 2) { order += it.id }

        assertEquals(listOf("a#1", "b#1", "a#2", "b#2"), order)
        assertEquals(EvalOutcome(StopReason.COMPLETE, ran = 2, skipped = 2), outcome)
    }

    @Test
    fun run_lastLineCutOff_runsThatTrialAgain() = runTest {
        evalRun(replying()).run(listOf(case("a"), case("b")), trials = 1)
        traces.writeText(traces.readText().trimEnd().dropLast(20))

        val outcome = evalRun(replying()).run(listOf(case("a"), case("b")), trials = 1)

        assertEquals(1, outcome.ran)
        assertEquals(setOf("a#1", "b#1"), TraceStore(traces).read().keys)
    }

    @Test
    fun run_networkError_retriesOnceAndLeavesTheTrialToRerun() = runTest {
        var requests = 0
        val offline = ScriptedGateway {
            requests++
            throw CoachException(CoachError.NETWORK)
        }

        evalRun(offline).run(listOf(case("a")), trials = 1)

        assertEquals(2, requests)
        assertEquals(ErrorClass.INFRA, TraceStore(traces).read().getValue("a#1").errorClass)
        assertEquals(1, evalRun(replying()).run(listOf(case("a")), trials = 1).ran)
    }

    @Test
    fun run_networkErrorThenSuccess_keepsAFailedAttemptInTheTrace() = runTest {
        var calls = 0
        val flaky = ScriptedGateway {
            if (calls++ == 0) throw CoachException(CoachError.NETWORK)
            emit(ModelEvent.Text("Hello."))
            emit(ModelEvent.Finished(CoachUsage()))
        }

        evalRun(flaky).run(listOf(case("a")), trials = 1)

        val trace = TraceStore(traces).read().getValue("a#1")
        assertEquals(ErrorClass.NONE, trace.errorClass)
        assertEquals(listOf(FailedAttempt("NETWORK", "CoachException: NETWORK", requests = 1)), trace.failedAttempts)
    }

    @Test
    fun run_threeCasesInARowFailOnTheNetwork_stopsInsteadOfFillingTheFile() = runTest {
        val offline = ScriptedGateway { throw CoachException(CoachError.NETWORK) }

        val outcome = evalRun(offline).run(List(6) { case("c$it") }, trials = 1)

        assertEquals(StopReason.INFRA_STREAK, outcome.reason)
        assertEquals(3, outcome.ran)
    }

    @Test
    fun run_aNetworkFailureBetweenGoodCases_doesNotStopTheRun() = runTest {
        var calls = 0
        val flaky = ScriptedGateway {
            // The second and third calls are the first case's attempt and its retry.
            if (calls++ in 1..2) throw CoachException(CoachError.NETWORK)
            emit(ModelEvent.Text("Hello."))
            emit(ModelEvent.Finished(CoachUsage()))
        }

        val outcome = evalRun(flaky).run(List(4) { case("c$it") }, trials = 1)

        assertEquals(StopReason.COMPLETE, outcome.reason)
        assertEquals(4, outcome.ran)
    }

    @Test
    fun run_threeSetupFailures_stops() = runTest {
        val rejected = ScriptedGateway { error("App Check token $SECRET is invalid") }

        val outcome = evalRun(rejected).run(List(5) { case("c$it") }, trials = 1)

        assertEquals(StopReason.SETUP, outcome.reason)
        assertEquals(3, outcome.ran)
        assertFalse(SECRET in traces.readText())
        assertTrue("[redacted]" in traces.readText())
    }

    @Test
    fun run_budgetTooSmallForACase_stopsBeforeStartingIt() = runTest {
        val outcome = evalRun(replying(), perDay = 7).run(listOf(case("a"), case("b")), trials = 1)

        assertEquals(EvalOutcome(StopReason.DAILY_BUDGET, ran = 1, skipped = 0), outcome)
    }

    @Test
    fun run_unknownErrorMidConversation_isGivenUpAfterThreeRuns() = runTest {
        val broken = ScriptedGateway {
            emit(ModelEvent.Text("Let me"))
            error("boom")
        }
        repeat(3) { evalRun(broken).run(listOf(case("a")), trials = 1) }

        val outcome = evalRun(broken).run(listOf(case("a")), trials = 1)

        assertEquals(EvalOutcome(StopReason.COMPLETE, ran = 0, skipped = 0, abandoned = 1), outcome)
    }

    @Test
    fun run_worldCorrectedSinceRecorded_runsThatCaseAgainAndKeepsTheOldLine() = runTest {
        evalRun(replying()).run(listOf(case("a"), case("b")), trials = 1)
        val corrected = case("a").copy(world = EvalWorld("empty", routines = emptyList()))

        val outcome = evalRun(replying()).run(listOf(corrected, case("b")), trials = 1)

        assertEquals(EvalOutcome(StopReason.COMPLETE, ran = 1, skipped = 1), outcome)
        assertEquals(3, TraceStore(traces).history().size)
        assertEquals(hashOf(corrected.world.toString()), TraceStore(traces).read().getValue("a#1").worldHash)
    }

    @Test
    fun run_modelChangedSinceRecorded_stopsBeforeAnyRequest() = runTest {
        evalRun(replying()).run(listOf(case("a")), trials = 1)

        val outcome = evalRun(replying(), model = "another-model").run(listOf(case("a")), trials = 2)

        assertEquals(StopReason.CHANGED_SINCE_RECORDED, outcome.reason)
        assertEquals(1, TraceStore(traces).history().size)
    }

    @Test
    fun run_recordsASnapshotOfTheWorldAndSetup() = runTest {
        evalRun(replying()).run(listOf(case("a")), trials = 1)

        assertTrue("\"schema\":$TRACE_SCHEMA" in traces.readText())
        val trace = TraceStore(traces).read().getValue("a#1")
        val snapshots = File(folder.root, "snapshots")
        assertTrue("EvalWorld" in File(snapshots, "${trace.worldHash}.txt").readText())
        assertTrue("rhythm coach" in File(snapshots, "${trace.setupHash}.txt").readText())
        assertEquals(hashOf(case("a").world.toString()), trace.worldHash)
    }

    private fun TestScope.evalRun(gateway: CoachGateway, perDay: Int = 450, model: String = "fake") = EvalRun(
        gateway = gateway,
        store = TraceStore(traces, secrets = listOf(SECRET)),
        limiter = RequestLimiter(
            File(folder.root, "budget.json"),
            perDay = perDay,
            timeSource = testScheduler.timeSource,
            today = { LocalDate(2026, 12, 11) },
        ),
        config = TraceConfig(promptVersion = 3, model = model, device = "jvm", build = "test"),
        timeSource = testScheduler.timeSource,
        now = { "2026-12-11T00:00:00Z" },
    )

    private fun case(id: String) = EvalCase(
        id = id,
        tags = CaseTags(Intent.LOOKUP, DataSituation.EMPTY, Phrasing.TERSE, Shape.SINGLE),
        world = EvalWorld("empty"),
        turns = listOf(CaseTurn("What are my anchors?")),
    )

    private fun replying() = ScriptedGateway {
        emit(ModelEvent.Text("Hello."))
        emit(ModelEvent.Finished(CoachUsage()))
    }
}

private class ScriptedGateway(
    private val script: suspend kotlinx.coroutines.flow.FlowCollector<ModelEvent>.(CoachInput) -> Unit,
) : CoachGateway {
    override fun send(
        conversation: ConversationId,
        setup: CoachSetup,
        input: CoachInput,
    ): Flow<ModelEvent> = flow { script(input) }

    override fun close(conversation: ConversationId) = Unit

    override suspend fun forgetUser() = Unit
}
