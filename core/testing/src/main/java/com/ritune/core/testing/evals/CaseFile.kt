package com.ritune.core.testing.evals

import com.ritune.core.models.coach.Decision
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where a question came from, so results can be split by author. */
enum class Source { TANVI, GENERATED, ADVERSARIAL, V1, PARAPHRASE }

/** One line of `evals/cases.jsonl`. The world is named, not stored, so the file stays readable. */
@Serializable
internal data class CaseLine(
    val id: String,
    val source: Source,
    val intent: Intent,
    val phrasing: Phrasing,
    val shape: Shape,
    val world: WorldRef,
    val turns: List<TurnLine>,
)

@Serializable
internal data class WorldRef(val profile: Profile, val seed: Long = 1)

@Serializable
internal data class TurnLine(
    val text: String,
    val decision: Decision = Decision.APPLY,
    val undoAfter: Boolean = false,
)

data class LoadedCase(val case: EvalCase, val source: Source)

object EvalCases {
    private val json = Json { ignoreUnknownKeys = false }

    fun load(): List<LoadedCase> = parse(
        checkNotNull(EvalCases::class.java.getResourceAsStream("/evals/cases.jsonl")) {
            "evals/cases.jsonl is missing from the resources"
        }.bufferedReader().readText()
    )

    internal fun parse(text: String): List<LoadedCase> = text.lineSequence()
        .filter { it.isNotBlank() }
        .map { json.decodeFromString<CaseLine>(it) }
        .map { line ->
            LoadedCase(
                EvalCase(
                    id = line.id,
                    tags = CaseTags(line.intent, line.world.profile.situation, line.phrasing, line.shape),
                    world = Worlds.build(line.world.profile, line.world.seed),
                    turns = line.turns.map { CaseTurn(it.text, it.decision, it.undoAfter) },
                ),
                line.source,
            )
        }
        .toList()
}

internal val Profile.situation: DataSituation
    get() = when (this) {
        Profile.DRIFTING_EVENINGS -> DataSituation.DRIFTING
        Profile.SHIFT_WORKER -> DataSituation.SHIFT_WORKER
        Profile.IRREGULAR -> DataSituation.IRREGULAR
        Profile.NEW_USER -> DataSituation.NEW_USER
        Profile.SPARSE -> DataSituation.SPARSE
        Profile.EMPTY -> DataSituation.EMPTY
        else -> DataSituation.STEADY
    }
