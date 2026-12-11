package com.ritune.core.testing.evals

import com.ritune.core.domain.ports.CoachGateway
import com.ritune.core.models.coach.CoachInput
import com.ritune.core.models.coach.CoachSetup
import com.ritune.core.models.coach.CoachUsage
import com.ritune.core.models.coach.ConversationId
import com.ritune.core.models.coach.ModelEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration
import kotlin.time.TimeSource

/** Paces and records every model request, so the production loop needs no changes. */
internal class RecordingGateway(
    private val real: CoachGateway,
    private val limiter: RequestLimiter,
    private val timeSource: TimeSource,
) : CoachGateway {
    val requests = mutableListOf<RequestTrace>()
    var failure: String? = null
        private set
    var waited: Duration = Duration.ZERO
        private set

    fun reset() {
        requests.clear()
        failure = null
        waited = Duration.ZERO
    }

    override fun send(
        conversation: ConversationId,
        setup: CoachSetup,
        input: CoachInput,
    ): Flow<ModelEvent> = flow {
        waited += limiter.acquire()
        val started = timeSource.markNow()
        val text = StringBuilder()
        val calls = mutableListOf<ToolCallTrace>()
        var usage = CoachUsage()
        try {
            real.send(conversation, setup, input).collect { event ->
                when (event) {
                    is ModelEvent.Text -> text.append(event.text)
                    is ModelEvent.ToolCallRequest ->
                        calls += ToolCallTrace(event.call.name, event.call.arguments)

                    is ModelEvent.Finished -> usage += event.usage
                }
                emit(event)
            }
        } catch (e: Throwable) {
            failure = generateSequence(e) { it.cause }
                .joinToString(" <- ") { "${it::class.simpleName}: ${it.message}" }
            throw e
        } finally {
            requests += RequestTrace(
                userMessage = (input as? CoachInput.UserMessage)?.text,
                toolResults = (input as? CoachInput.ToolResults)?.results.orEmpty().map {
                    ToolResultTrace(it.call.name, it.call.arguments, it.json)
                },
                text = text.toString(),
                toolCalls = calls,
                inputTokens = usage.inputTokens,
                outputTokens = usage.outputTokens,
                thinkingTokens = usage.thinkingTokens,
                latencyMs = started.elapsedNow().inWholeMilliseconds,
            )
        }
    }

    override fun close(conversation: ConversationId) = real.close(conversation)

    override suspend fun forgetUser() = real.forgetUser()
}
