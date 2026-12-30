package com.ritune.core.testing.evals

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Writes what is true in every world the case file uses, for analysis scripts. It only runs when
 * ORACLE_EXPORT names the file to write, so a normal test run never touches the repository.
 */
class OracleExportTest {
    @Test
    fun export() {
        val target = System.getenv("ORACLE_EXPORT")
        assumeTrue("ORACLE_EXPORT is not set", !target.isNullOrBlank())
        val worlds = EvalCases.load().map { it.case.world }.distinctBy { it.id }

        val out = buildJsonObject {
            worlds.forEach { world ->
                val facts = WorldFacts(world)
                putJsonObject(world.id) {
                    put("now", world.now.toString())
                    putJsonObject("weeks") {
                        (0..3).forEach { offset ->
                            val w = facts.week(offset)
                            putJsonObject("$offset") {
                                put("first_day", w.firstDay.toString())
                                put("last_day", w.lastDay.toString())
                                put("has_enough_data", w.hasEnoughData)
                                put("logged_days", w.loggedDays)
                                put("consistency", w.consistencyPercent.json())
                                put("steadiest", w.steadiestAnchor.json())
                                put("steady_by_day", buildJsonArray { w.steadyPercentByDay.forEach { add(it.json()) } })
                                putJsonObject("anchors") {
                                    w.anchors.forEach { a ->
                                        putJsonObject(a.id) {
                                            put("name", a.name)
                                            put("target", a.target?.toString().json())
                                            put("usual", a.usual?.toString().json())
                                            put("drift", a.driftMinutes.json())
                                            put("logs_this_week", a.logsThisWeek)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    putJsonObject("logs") {
                        world.anchors.forEach { anchor ->
                            putJsonArray(anchor.id.value) {
                                facts.logs(anchor.id.value, 21).forEach { add(buildJsonObject { put("date", it.date.toString()); put("time", it.time) }) }
                            }
                        }
                    }
                    putJsonObject("runs") {
                        listOf(7, 30).forEach { days ->
                            val r = facts.runs(days)
                            putJsonObject("$days") {
                                put("total", r.total); put("finished", r.finished); put("stopped", r.stopped)
                                putJsonObject("stopped_by_routine") { r.stoppedByRoutine.forEach { (k, v) -> put(k, v) } }
                            }
                        }
                    }
                    putJsonArray("routines") {
                        facts.routines().forEach { r ->
                            add(buildJsonObject {
                                put("name", r.name); put("total", r.total)
                                put("steps", buildJsonArray { r.steps.forEach { add(buildJsonArray { add(JsonPrimitive(it.first)); add(JsonPrimitive(it.second)) }) } })
                            })
                        }
                    }
                    putJsonObject("targets") { facts.targets().forEach { (k, v) -> put(k, v?.toString().json()) } }
                }
            }
        }
        File(target).writeText(out.toString())
    }

    private fun Int?.json(): JsonElement = if (this == null) JsonNull else JsonPrimitive(this)
    private fun String?.json(): JsonElement = if (this == null) JsonNull else JsonPrimitive(this)
}
