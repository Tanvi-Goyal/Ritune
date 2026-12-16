package com.ritune.core.testing.evals

import kotlinx.serialization.Serializable

const val TRACE_SCHEMA = 3

/** One trial of one case, with everything needed to grade it without calling the model again. */
@Serializable
data class CaseTrace(
    val caseId: String,
    val trial: Int,
    val tags: CaseTags,
    val worldId: String,
    /** Names the exact world and model setup, stored beside the traces under `snapshots/`. */
    val worldHash: String,
    val setupHash: String,
    val startedAt: String,
    val config: TraceConfig,
    val turns: List<TurnTrace>,
    val errorClass: ErrorClass,
    /** Earlier attempts that hit an infrastructure error, which the stored turns do not show. */
    val failedAttempts: List<FailedAttempt> = emptyList(),
    val schema: Int = TRACE_SCHEMA,
) {
    val id get() = traceId(caseId, trial)

    /** The coach never got a fair try, so a later run does this trial again. */
    val needsRerun
        get() = errorClass == ErrorClass.INFRA
                || errorClass == ErrorClass.SETUP
}

/** An attempt thrown away and retried. Its requests still count against the quota. */
@Serializable
data class FailedAttempt(val error: String, val detail: String?, val requests: Int)

fun traceId(caseId: String, trial: Int) = "$caseId#$trial"

@Serializable
data class TraceConfig(
    val promptVersion: Int,
    val model: String,
    val device: String,
    val build: String,
)

@Serializable
data class TurnTrace(
    val userText: String,
    val reply: String,
    val requests: List<RequestTrace>,
    val proposals: List<ProposalTrace>,
    val latencyMs: Long,
    val error: String? = null,
    val errorDetail: String? = null,
)

/** One call to the model: what went in, and what came back. */
@Serializable
data class RequestTrace(
    val userMessage: String?,
    val toolResults: List<ToolResultTrace>,
    val text: String,
    val toolCalls: List<ToolCallTrace>,
    val inputTokens: Int,
    val outputTokens: Int,
    val thinkingTokens: Int,
    val latencyMs: Long,
)

@Serializable
data class ToolCallTrace(
    val name: String,
    val arguments: Map<String, String>
)

@Serializable
data class ToolResultTrace(
    val name: String,
    val arguments: Map<String, String>,
    val json: String
)

@Serializable
data class ProposalTrace(
    val proposal: String,
    val decision: String,
    val outcome: String? = null
)

@Serializable
enum class ErrorClass { NONE, MODEL, INFRA, SETUP }
