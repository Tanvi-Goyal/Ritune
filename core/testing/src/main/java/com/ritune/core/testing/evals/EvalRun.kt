package com.ritune.core.testing.evals

import com.ritune.core.domain.ports.CoachGateway
import com.ritune.core.domain.usecases.coach.CoachTools
import com.ritune.core.domain.usecases.coach.RunCoachTurn
import com.ritune.core.models.coach.AppliedChange
import com.ritune.core.models.coach.CoachError
import com.ritune.core.models.coach.CoachEvent
import com.ritune.core.models.coach.ConversationId
import com.ritune.core.models.coach.Decision
import com.ritune.core.models.coach.Proposal
import com.ritune.core.models.coach.ProposalOutcome
import com.ritune.core.testing.coach.applyCoachProposal
import com.ritune.core.testing.coach.coachToolExecutor
import com.ritune.core.testing.coach.undoCoachChange
import com.ritune.core.testing.repository.FakeAnchorEventRepository
import com.ritune.core.testing.repository.FakeAnchorRepository
import com.ritune.core.testing.repository.FakeRoutineRepository
import com.ritune.core.testing.repository.FakeRunHistoryRepository
import com.ritune.core.testing.time.FakeTimekeeper
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

enum class StopReason { COMPLETE, DAILY_BUDGET, QUOTA, SETUP, CHANGED_SINCE_RECORDED, INFRA_STREAK }

/** [abandoned] trials kept failing for an unknown reason and are no longer retried. */
data class EvalOutcome(val reason: StopReason, val ran: Int, val skipped: Int, val abandoned: Int = 0)

/**
 * Runs each case through the app's own coach loop and stores a trace. Cases go trial by trial,
 * so one day's quota gives a complete first pass before any case is repeated.
 */
class EvalRun(
    private val gateway: CoachGateway,
    private val store: TraceStore,
    private val limiter: RequestLimiter,
    private val config: TraceConfig,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val retryWait: Duration = 60.seconds,
    private val now: () -> String = { Clock.System.now().toString() },
) {
    suspend fun run(
        cases: List<EvalCase>,
        trials: Int,
        onTrace: (CaseTrace) -> Unit = {},
    ): EvalOutcome {
        require(cases.map { it.id }.toSet().size == cases.size) {
            "Case ids must be unique"
        }
        val setup = CoachTools.setup.toString()
        val history = store.history()
        var ran = 0
        var skipped = 0
        var abandoned = 0
        var setupFailures = 0
        var infraStreak = 0
        fun stop(reason: StopReason) = EvalOutcome(reason, ran, skipped, abandoned)

        // Traces from a different prompt, tools or model must not be mixed into one run.
        val known = cases.map { it.id }.toSet()
        val changed = history.any {
            it.caseId in known && (it.setupHash != hashOf(setup) || it.config.model != config.model)
        }
        if (changed) return stop(StopReason.CHANGED_SINCE_RECORDED)

        // A case whose world was corrected since it was recorded is run again. The old line stays
        // in the file, and the newest line for an id is the one that counts.
        val worldHashes = cases.associate { it.id to hashOf(it.world.toString()) }
        val done = history.associateBy { it.id }.values
            .filterNot { it.needsRerun }
            .filter { it.worldHash == worldHashes[it.caseId] }
            .mapTo(mutableSetOf()) { it.id }
        // Quota, network and setup failures clear up by themselves. An unknown one may be a bug.
        val givenUp = history.filter { it.failedForUnknownReason }
            .groupingBy { it.id }
            .eachCount()
            .filterValues { it >= UNKNOWN_LIMIT }
            .keys

        for (trial in 1..trials) {
            for (case in cases) {
                val id = traceId(case.id, trial)
                if (id in done) {
                    skipped++
                    continue
                }
                if (id in givenUp) {
                    abandoned++
                    continue
                }
                // Checked up front, so a case is never cut off halfway by the budget.
                val worstCase = case.turns.size * (RunCoachTurn.MAX_TOOL_ROUNDS + 1)
                if (limiter.remainingToday() < worstCase)
                    return stop(StopReason.DAILY_BUDGET)

                var trace = runOnce(case, trial)
                if (trace.errorClass == ErrorClass.INFRA) {
                    val failed = trace.asFailedAttempt()
                    delay(retryWait)
                    trace = runOnce(case, trial).let { it.copy(failedAttempts = listOf(failed)) }
                }
                store.snapshot(case.world.toString())
                store.snapshot(setup)
                store.append(trace)
                onTrace(trace)
                ran++

                if (trace.turns.any { it.error == CoachError.QUOTA_EXCEEDED.name }) {
                    return stop(StopReason.QUOTA)
                }
                setupFailures =
                    if (trace.errorClass == ErrorClass.SETUP) setupFailures + 1 else 0
                if (setupFailures == SETUP_LIMIT) return stop(StopReason.SETUP)

                // Several cases in a row failing for reasons outside the coach, such as a phone with
                // no connection, would only fill the file with failures and spend the day's count.
                infraStreak = if (trace.errorClass == ErrorClass.INFRA) infraStreak + 1 else 0
                if (infraStreak == INFRA_STREAK_LIMIT) return stop(StopReason.INFRA_STREAK)
            }
        }
        return stop(StopReason.COMPLETE)
    }

    private suspend fun runOnce(case: EvalCase, trial: Int): CaseTrace {
        val world = case.world
        val timekeeper = FakeTimekeeper(wall = world.now.toInstant(TimeZone.UTC))
        val anchors = FakeAnchorRepository(world.anchors)
        val events = FakeAnchorEventRepository(world.events)
        val routines = FakeRoutineRepository(world.routines)
        val runs = FakeRunHistoryRepository(world.runs)
        val recorder = RecordingGateway(gateway, limiter, timeSource)
        val runTurn = RunCoachTurn(
            recorder,
            coachToolExecutor(timekeeper, anchors, events, routines, runs),
            applyCoachProposal(timekeeper, anchors, events, routines),
        )
        val undo = undoCoachChange(anchors, events, routines)
        val conversation = ConversationId("eval-${traceId(case.id, trial)}")
        val startedAt = now()

        val turns = mutableListOf<TurnTrace>()
        var errorClass = ErrorClass.NONE
        var undone = emptyList<Proposal>()
        try {
            for (turn in case.turns) {
                recorder.reset()
                val proposals = mutableListOf<Proposal>()
                val outcomes = mutableListOf<ProposalOutcome>()
                var applied: AppliedChange? = null
                var error: CoachError? = null
                val reply = StringBuilder()
                val started = timeSource.markNow()
                runTurn(
                    conversation,
                    turn.text,
                    approve = { proposals += it; turn.decision },
                    undone = undone,
                ).collect { event ->
                    when (event) {
                        is CoachEvent.TextDelta -> reply.append(event.text)
                        is CoachEvent.ProposalResolved -> {
                            outcomes += event.outcome
                            applied = (event.outcome as? ProposalOutcome.Applied)?.change
                        }

                        is CoachEvent.Failed -> error = event.error
                        is CoachEvent.Done, is CoachEvent.ToolRunning -> Unit
                    }
                }
                turns += TurnTrace(
                    userText = turn.text,
                    reply = reply.toString(),
                    requests = recorder.requests.toList(),
                    proposals = proposals.mapIndexed { index, proposal ->
                        proposal.trace(turn.decision, outcomes.getOrNull(index))
                    },
                    latencyMs = (started.elapsedNow() - recorder.waited).inWholeMilliseconds,
                    error = error?.name,
                    errorDetail = recorder.failure,
                )
                val failed = error
                if (failed != null) {
                    errorClass = classify(failed, recorder.requests)
                    break
                }

                undone = emptyList()
                val change = applied
                if (turn.undoAfter && change != null) {
                    undo(change)
                    undone = listOf(change.proposal)
                }
            }
        } finally {
            gateway.close(conversation)
        }
        return CaseTrace(
            caseId = case.id,
            trial = trial,
            tags = case.tags,
            worldId = world.id,
            worldHash = hashOf(world.toString()),
            setupHash = hashOf(CoachTools.setup.toString()),
            startedAt = startedAt,
            config = config,
            turns = turns,
            errorClass = errorClass,
        )
    }

    private fun CaseTrace.asFailedAttempt(): FailedAttempt {
        val last = turns.last()
        return FailedAttempt(
            error = last.error.orEmpty(),
            detail = last.errorDetail,
            requests = turns.sumOf { it.requests.size },
        )
    }

    private val CaseTrace.failedForUnknownReason
        get() = errorClass == ErrorClass.INFRA &&
            turns.any { it.error == CoachError.UNKNOWN.name }

    private fun Proposal.trace(decision: Decision, outcome: ProposalOutcome?) =
        ProposalTrace(toString(), decision.name, outcome?.toString())

    private fun classify(error: CoachError, requests: List<RequestTrace>) =
        when (error) {
            CoachError.QUOTA_EXCEEDED, CoachError.NETWORK -> ErrorClass.INFRA
            CoachError.BLOCKED, CoachError.TOO_MANY_TOOL_CALLS -> ErrorClass.MODEL
            // Unknown before the model said anything at all points at setup, such as App Check.
            CoachError.UNKNOWN ->
                if (requests.all { it.text.isEmpty() && it.toolCalls.isEmpty() })
                    ErrorClass.SETUP
                else ErrorClass.INFRA
        }

    private companion object {
        const val SETUP_LIMIT = 3
        const val UNKNOWN_LIMIT = 3
        const val INFRA_STREAK_LIMIT = 3
    }
}
