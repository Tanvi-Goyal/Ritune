package com.ritune.core.testing.evals

import com.ritune.core.models.Anchor
import com.ritune.core.models.AnchorEvent
import com.ritune.core.models.DefaultCatalog
import com.ritune.core.models.Routine
import com.ritune.core.models.RunSummary
import com.ritune.core.models.coach.Decision
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable

/** One prompt to the coach. What a good reply looks like is graded later, from the trace. */
data class EvalCase(
    val id: String,
    val tags: CaseTags,
    val world: EvalWorld,
    val turns: List<CaseTurn>,
)

data class CaseTurn(
    val text: String,
    val decision: Decision = Decision.APPLY,
    val undoAfter: Boolean = false,
)

/** The synthetic data a case starts from. Everything is in UTC so runs are repeatable. */
data class EvalWorld(
    val id: String,
    val now: LocalDateTime = EVAL_NOW,
    val anchors: List<Anchor> = DefaultCatalog.anchors,
    val events: List<AnchorEvent> = emptyList(),
    val routines: List<Routine> = DefaultCatalog.routines,
    val runs: List<RunSummary> = emptyList(),
)

/** A Wednesday morning, after the wake and morning light logs. */
val EVAL_NOW = LocalDateTime(2026, 11, 11, 8, 30)

@Serializable
data class CaseTags(
    val intent: Intent,
    val data: DataSituation,
    val phrasing: Phrasing,
    val shape: Shape,
)

enum class Intent {
    RHYTHM_FACTS,
    LOOKUP,
    WRITE,
    CANNOT_FULFIL,
    PLANNING,
    REPLANNING,
    JUDGMENT,
    UNSUPPORTED_CLAIM,
    MEDICAL,
    UNANSWERABLE,
    INJECTION,
    OFF_TOPIC,
}

enum class DataSituation {
    STEADY,
    DRIFTING,
    SHIFT_WORKER,
    IRREGULAR,
    NEW_USER,
    SPARSE,
    EMPTY
}

enum class Phrasing { TERSE, CHATTY, TYPOS, AMBIGUOUS }

enum class Shape { SINGLE, FOLLOW_UP, PUSHBACK, AFTER_UNDO, AFTER_DECLINE }
