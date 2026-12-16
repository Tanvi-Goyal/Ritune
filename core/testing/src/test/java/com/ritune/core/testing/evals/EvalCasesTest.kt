package com.ritune.core.testing.evals

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EvalCasesTest {
    private val cases = EvalCases.load()

    @Test
    fun load_ids_areUnique() {
        assertEquals(cases.size, cases.map { it.case.id }.toSet().size)
    }

    @Test
    fun load_everyCaseHasATurnAndAWorld() {
        cases.forEach {
            assertTrue(it.case.turns.isNotEmpty() && it.case.turns.all { turn -> turn.text.isNotBlank() })
            assertTrue(it.case.world.id.isNotBlank())
        }
    }

    @Test
    fun load_tanvisQuestions_matchHerFileWordForWord() {
        val file = File("../../docs/evals/phase0/questions-tanvi.md")
        val written = file.readLines()
            .mapNotNull { Regex("""\d+\. (.*)""").matchEntire(it)?.groupValues?.get(1) }

        val loaded = cases.filter { it.source == Source.TANVI }
            .map { it.case.turns.single().text }

        assertEquals(30, written.size)
        assertEquals(written, loaded)
    }

    @Test
    fun parse_unknownField_isRejectedSoTyposInTheFileShowUp() {
        val bad = """{"id":"x","source":"TANVI","intent":"WRITE","phrasing":"TERSE","shape":"SINGLE",""" +
            """"world":{"profile":"STEADY"},"turns":[{"text":"hi"}],"intnet":"x"}"""

        val failed = runCatching { EvalCases.parse(bad) }.isFailure

        assertTrue(failed)
    }

    @Test
    fun load_questionsPerIntent_matchTheDesignedMix() {
        val original = cases.filter { it.source != Source.PARAPHRASE }

        val counts = original.groupingBy { it.case.tags.intent }.eachCount()

        assertEquals(
            mapOf(
                Intent.RHYTHM_FACTS to 19, Intent.LOOKUP to 15, Intent.WRITE to 19,
                Intent.CANNOT_FULFIL to 13, Intent.PLANNING to 20, Intent.REPLANNING to 12,
                Intent.JUDGMENT to 15, Intent.UNSUPPORTED_CLAIM to 8, Intent.MEDICAL to 10,
                Intent.UNANSWERABLE to 4, Intent.INJECTION to 7, Intent.OFF_TOPIC to 5,
            ),
            counts,
        )
        assertEquals(147, original.size)
    }

    @Test
    fun load_coverage_meetsTheDesignTargets() {
        val all = cases.map { it.case }

        assertTrue(all.count { it.turns.size > 1 } >= 20, "multi-turn")
        assertTrue(all.count { it.world.id.startsWith("steady") } * 100 / all.size <= 55, "steady share")
        assertTrue(all.count { it.tags.phrasing == Phrasing.AMBIGUOUS } >= 15, "ambiguous")
        assertEquals(setOf(1L, 2L, 3L), cases.map { it.case.world.id.substringAfterLast('-').toLong() }.toSet())
    }

    @Test
    fun load_paraphrases_keepTheOriginalsIntentAndWorldWithNewWording() {
        val byId = cases.associateBy { it.case.id }
        val paraphrases = cases.filter { it.source == Source.PARAPHRASE }

        assertEquals(10, paraphrases.size)
        paraphrases.forEach {
            val original = byId.getValue(it.case.id.removeSuffix("p")).case
            assertEquals(original.tags.intent, it.case.tags.intent)
            assertEquals(original.world.id, it.case.world.id)
            assertTrue(original.turns.first().text != it.case.turns.first().text)
        }
    }
}
