package com.ritune.core.testing.evals

import com.ritune.core.models.coach.ToolCall
import com.ritune.core.testing.coach.coachToolExecutor
import com.ritune.core.testing.repository.FakeAnchorEventRepository
import com.ritune.core.testing.repository.FakeAnchorRepository
import com.ritune.core.testing.repository.FakeRoutineRepository
import com.ritune.core.testing.repository.FakeRunHistoryRepository
import com.ritune.core.testing.time.FakeTimekeeper
import com.ritune.core.domain.usecases.coach.ToolOutcome
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The oracle and the app's own tools must agree on every world, or one of them is wrong. */
class WorldFactsTest {
    private val worlds = Profile.entries.flatMap { profile -> listOf(1L, 2L, 3L).map { Worlds.build(profile, it) } }

    @Test
    fun week_agreesWithGetWeekRhythm_onEveryWorldAndOffset() = runTest {
        worlds.forEach { world ->
            val facts = WorldFacts(world)
            (0..3).forEach { offset ->
                val tool = call(world, "get_week_rhythm", mapOf("week_offset" to "$offset"))
                val expected = facts.week(offset)
                val label = "${world.id} week $offset"

                assertEquals(expected.consistencyPercent, tool.intOrNull("consistency_percent"), "$label consistency")
                assertEquals(expected.steadiestAnchor, tool.stringOrNull("steadiest_anchor"), "$label steadiest")
                assertEquals(expected.hasEnoughData, tool["has_enough_data"]!!.jsonPrimitive.content.toBoolean(), "$label enough")
                assertEquals(expected.loggedDays, tool["logged_days_last_21"]!!.jsonPrimitive.int, "$label logged days")
                assertEquals(expected.steadyPercentByDay, tool["days"]!!.jsonArray.map { it.jsonObject.intOrNull("steady_percent") }, "$label days")
                tool["anchors"]!!.jsonArray.map { it.jsonObject }.zip(expected.anchors).forEach { (actual, want) ->
                    assertEquals(want.id, actual.stringOrNull("id"), label)
                    assertEquals(want.usual?.toString(), actual.stringOrNull("usual_time"), "$label ${want.id} usual")
                    assertEquals(want.target?.toString(), actual.stringOrNull("target_time"), "$label ${want.id} target")
                    assertEquals(want.driftMinutes, actual.intOrNull("drift_minutes"), "$label ${want.id} drift")
                    assertEquals(want.logsThisWeek, actual["logs_this_week"]!!.jsonPrimitive.int, "$label ${want.id} logs")
                }
            }
        }
    }

    @Test
    fun logs_agreeWithGetAnchorEvents_onEveryWorld() = runTest {
        worlds.forEach { world ->
            val facts = WorldFacts(world)
            world.anchors.forEach { anchor ->
                listOf(1, 7, 21).forEach { days ->
                    val tool = call(world, "get_anchor_events", mapOf("anchor_id" to anchor.id.value, "days" to "$days"))
                    val actual = tool["logs"]!!.jsonArray.map { it.jsonObject.stringOrNull("date") to it.jsonObject.stringOrNull("time") }
                    val expected = facts.logs(anchor.id.value, days).map { it.date.toString() to it.time }

                    assertEquals(expected, actual, "${world.id} ${anchor.id.value} $days days")
                }
            }
        }
    }

    @Test
    fun runs_agreeWithGetRunHistory_onEveryWorld() = runTest {
        worlds.forEach { world ->
            listOf(1, 7, 21).forEach { days ->
                val tool = call(world, "get_run_history", mapOf("days" to "$days"))
                val expected = WorldFacts(world).runs(days)

                assertEquals(expected.total, tool["total_runs"]!!.jsonPrimitive.int, "${world.id} $days total")
                assertEquals(expected.finished, tool["finished_runs"]!!.jsonPrimitive.int, "${world.id} $days finished")
                assertEquals(expected.stopped, tool["stopped_runs"]!!.jsonPrimitive.int, "${world.id} $days stopped")
            }
        }
    }

    @Test
    fun routinesAndTargets_agreeWithTheTools_onEveryWorld() = runTest {
        worlds.forEach { world ->
            val facts = WorldFacts(world)
            val routines = call(world, "get_routines")["routines"]!!.jsonArray.map { it.jsonObject }
            assertEquals(
                facts.routines(),
                routines.map { r ->
                    WorldFacts.RoutineFacts(
                        r.stringOrNull("name")!!,
                        r.stringOrNull("total_duration")!!,
                        r["steps"]!!.jsonArray.map { it.jsonObject.stringOrNull("title")!! to it.jsonObject.stringOrNull("duration")!! },
                    )
                },
                world.id,
            )
            val anchors = call(world, "get_anchors")["anchors"]!!.jsonArray.map { it.jsonObject }
            assertEquals(
                facts.targets().mapValues { it.value?.toString() },
                anchors.associate { it.stringOrNull("name")!! to it.stringOrNull("target_time") },
                world.id,
            )
        }
    }

    @Test
    fun week_steadyWorld_isFullyConsistent_andDriftingEveningsIsNot() {
        assertEquals(100, WorldFacts(Worlds.build(Profile.STEADY)).week().consistencyPercent)
        val drifting = WorldFacts(Worlds.build(Profile.DRIFTING_EVENINGS)).week()
        assertEquals(true, drifting.consistencyPercent!! < 100)
        assertEquals(true, drifting.anchors.first { it.id == "shutdown" }.driftMinutes!! >= 60)
    }

    @Test
    fun week_emptyWorld_hasNothingToScore() {
        val week = WorldFacts(Worlds.build(Profile.EMPTY)).week()

        assertNull(week.consistencyPercent)
        assertNull(week.steadiestAnchor)
        assertEquals(false, week.hasEnoughData)
    }

    private suspend fun call(world: EvalWorld, tool: String, args: Map<String, String> = emptyMap()): JsonObject {
        val executor = coachToolExecutor(
            FakeTimekeeper(wall = world.now.toInstant(TimeZone.UTC)),
            FakeAnchorRepository(world.anchors),
            FakeAnchorEventRepository(world.events),
            FakeRoutineRepository(world.routines),
            FakeRunHistoryRepository(world.runs),
        )
        val outcome = executor.execute(ToolCall(tool, tool, args))
        val json = (outcome as ToolOutcome.Done).result.json
        return Json.parseToJsonElement(json).jsonObject
    }

    private fun JsonObject.stringOrNull(key: String): String? = this[key].let { if (it == null || it is JsonNull) null else it.jsonPrimitive.contentOrNull }

    private fun JsonObject.intOrNull(key: String): Int? = this[key].let { if (it == null || it is JsonNull) null else it.jsonPrimitive.intOrNull }
}
