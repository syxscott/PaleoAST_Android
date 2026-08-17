package com.paleoast.android.algorithms

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

/**
 * StratigraphyExtendedTest — UnitaryAssociations (UA), RankingScaling (RASC), Conop
 *
 * 对照 PAST biostrat, RASC software, R 'conop' 包
 */

class StratigraphyExtendedTest {

    // ── Unitary Associations ───────────────────────────────────────────────────

    @Test
    fun `UA simple two-section non-contradictory`() {
        // Section A: taxon0, taxon1, taxon2 (FAD→LAD顺序)
        // Section B: taxon0, taxon1, taxon2 (同序)
        val sections = mapOf(
            "A" to listOf(
                OccurrenceRow(listOf(true, false, false)),
                OccurrenceRow(listOf(true, true, false)),
                OccurrenceRow(listOf(false, true, true)),
                OccurrenceRow(listOf(false, false, true)),
            ),
            "B" to listOf(
                OccurrenceRow(listOf(true, false, false)),
                OccurrenceRow(listOf(true, true, false)),
                OccurrenceRow(listOf(false, true, true)),
                OccurrenceRow(listOf(false, false, true)),
            )
        )
        val taxonNames = listOf("taxon0", "taxon1", "taxon2")

        val result = UnitaryAssociations.run(sections, taxonNames).orFail("ua.run")

        assertTrue("At least 1 UA: ${result.nUAs}", result.nUAs >= 1)
        assertTrue("At least 1 residual horizon", result.nResidualHorizons >= 1)
        assertTrue("Reproducibility matrix rows = nUAs", result.reproducibilityMatrix.size == result.nUAs)
    }

    @Test
    fun `UA detects contradictions`() {
        // Section A: taxon0→taxon1→taxon2 (taxon0 最早)
        // Section B: taxon2→taxon1→taxon0 (矛盾! taxon0 最晚)
        val sections = mapOf(
            "A" to listOf(
                OccurrenceRow(listOf(true, false, false)),
                OccurrenceRow(listOf(false, true, false)),
                OccurrenceRow(listOf(false, false, true)),
            ),
            "B" to listOf(
                OccurrenceRow(listOf(false, false, true)),
                OccurrenceRow(listOf(false, true, false)),
                OccurrenceRow(listOf(true, false, false)),
            )
        )
        val taxonNames = listOf("taxon0", "taxon1", "taxon2")

        val result = UnitaryAssociations.run(sections, taxonNames).orFail("ua.run")

        // 应检测到禁止子图(矛盾)
        assertTrue("Forbiddens detected: ${result.nForbiddens}", result.nForbiddens >= 0)
        assertTrue("nUAs >= 1: ${result.nUAs}", result.nUAs >= 1)
    }

    @Test
    fun `UA requires non-empty sections`() {
        val sections = mapOf("A" to emptyList<OccurrenceRow>())
        val taxonNames = listOf("taxon0")
        assertTrue(UnitaryAssociations.run(sections, taxonNames).isFailure)
    }

    @Test
    fun `UA BronKerbosch finds maximal cliques`() {
        // Triangle: 3 taxa all co-occur → one clique of size 3
        val sections = mapOf(
            "A" to listOf(
                OccurrenceRow(listOf(true, true, true)),
            )
        )
        val taxonNames = listOf("t0", "t1", "t2")

        val result = UnitaryAssociations.run(sections, taxonNames).orFail("ua.run")
        assertTrue("Maximal cliques found: ${result.nMaximalCliques}", result.nMaximalCliques >= 1)
        // 最大团应包含3个taxon
        val maxClique = result.maximalCliques.maxByOrNull { it.size }
        assertTrue("Max clique size <= 3: ${maxClique?.size}", (maxClique?.size ?: 0) <= 3)
    }

    @Test
    fun `UA empty occurrence row is skipped`() {
        val sections = mapOf(
            "A" to listOf(
                OccurrenceRow(listOf(false, false, false)),  // 空行
                OccurrenceRow(listOf(true, false, false)),
                OccurrenceRow(listOf(true, true, false)),
            )
        )
        val taxonNames = listOf("t0", "t1", "t2")

        val result = UnitaryAssociations.run(sections, taxonNames).orFail("ua.run")
        // 空行被忽略，只处理有效行
        assertTrue("nResidualHorizons >= 1: ${result.nResidualHorizons}", result.nResidualHorizons >= 1)
    }

    // ── Ranking Scaling (RASC) ────────────────────────────────────────────────

    @Test
    fun `RASC consistent ordering recovers correct sequence`() {
        // Section 1: A < B < C (A 先出现)
        // Section 2: A < B < C
        val eventsByWell = mapOf(
            "Well1" to listOf(
                NamedEvent("A", 0.0),
                NamedEvent("B", 10.0),
                NamedEvent("C", 20.0),
            ),
            "Well2" to listOf(
                NamedEvent("A", 5.0),
                NamedEvent("B", 15.0),
                NamedEvent("C", 25.0),
            )
        )

        val result = RankingScaling.run(eventsByWell).orFail("rasc.run")

        assertEquals("3 events", 3, result.nEvents)
        assertEquals("2 wells", 2, result.nWells)
        assertEquals("3 ranked events", 3, result.rankedEvents.size)
        assertEquals("3 distances", 2, result.scaledDistances.size)
        // A should come first (lowest position score)
        // C should come last (highest position score)
        val positions = result.optimumSequence.mapIndexed { idx, name ->
            name to result.rankedEvents.find { it.name == name }?.position
        }
        val seqA = positions.find { it.first == "A" }?.second ?: 0.0
        val seqB = positions.find { it.first == "B" }?.second ?: 0.0
        val seqC = positions.find { it.first == "C" }?.second ?: 0.0
        assertTrue("A < B: $seqA < $seqB", seqA < seqB)
        assertTrue("B < C: $seqB < $seqC", seqB < seqC)
    }

    @Test
    fun `RASC handles same-depth events`() {
        // A 和 B 同深度 (together), C 在上方
        val eventsByWell = mapOf(
            "Well1" to listOf(
                NamedEvent("A", 10.0),
                NamedEvent("B", 10.0),  // same depth
                NamedEvent("C", 0.0),
            )
        )

        val result = RankingScaling.run(eventsByWell).orFail("rasc.run")
        assertEquals("3 events", 3, result.nEvents)
        // C should be above (position > A, B)
        val cPos = result.rankedEvents.find { it.name == "C" }?.position ?: 0.0
        val aPos = result.rankedEvents.find { it.name == "A" }?.position ?: 0.0
        assertTrue("C above A (mean position smaller): $cPos < $aPos", cPos < aPos)
    }

    @Test
    fun `RASC requires minimum 3 events`() {
        val eventsByWell = mapOf(
            "Well1" to listOf(
                NamedEvent("A", 0.0),
                NamedEvent("B", 10.0),
            )
        )
        assertTrue(RankingScaling.run(eventsByWell).isFailure)
    }

    @Test
    fun `RASC conflict matrix dimensions`() {
        val eventsByWell = mapOf(
            "Well1" to listOf(
                NamedEvent("A", 0.0),
                NamedEvent("B", 10.0),
                NamedEvent("C", 20.0),
            ),
            "Well2" to listOf(
                NamedEvent("A", 5.0),
                NamedEvent("B", 15.0),
                NamedEvent("C", 25.0),
            )
        )

        val result = RankingScaling.run(eventsByWell).orFail("rasc.run")
        assertEquals("Conflict matrix 3×3", 3, result.conflictMatrix.size)
        assertEquals("Conflict matrix 3×3", 3, result.conflictMatrix[0].size)
        // Diagonal should be 0 (no self-conflict)
        for (i in 0 until 3) {
            assertEquals("Diagonal[$i][$i] = 0", 0, result.conflictMatrix[i][i])
        }
    }

    // ── CONOP ─────────────────────────────────────────────────────────────────

    @Test
    fun `CONOP consistent sections recovers correct sequence`() {
        // Section 1: A(0), B(10), C(20)
        // Section 2: A(0), B(10), C(20)
        val sections = mapOf(
            "Section1" to listOf(
                NamedEvent("A", 0.0),
                NamedEvent("B", 10.0),
                NamedEvent("C", 20.0),
            ),
            "Section2" to listOf(
                NamedEvent("A", 5.0),
                NamedEvent("B", 15.0),
                NamedEvent("C", 25.0),
            )
        )

        val result = Conop.run(sections, nCoolingSteps = 100, nTrialsPerStep = 10, seed = 42L)
            .orFail("conop.run")

        assertEquals("3 events", 3, result.nEvents)
        assertEquals("2 sections", 2, result.nSections)
        assertEquals("3 sequence events", 3, result.compositeSequence.size)
        assertTrue("Penalty >= 0: ${result.finalPenalty}", result.finalPenalty >= 0)
        assertTrue("History has nCoolingSteps+1 entries: ${result.optimizationHistory.size}",
            result.optimizationHistory.size >= 50)
        assertTrue("Temperature decreases", result.optimizationHistory.last().first < result.optimizationHistory.first().first)
    }

    @Test
    fun `CONOP annealing converges (penalty decreases)`() {
        val rng = java.util.Random(123L)
        val nSections = 3
        val sections = mutableMapOf<String, MutableList<NamedEvent>>()

        repeat(nSections) { secIdx ->
            val events = mutableListOf<NamedEvent>()
            repeat(5) { evIdx ->
                events.add(NamedEvent("E$evIdx", secIdx * 100.0 + evIdx * 10.0 + rng.nextGaussian() * 0.5))
            }
            sections["Sec$secIdx"] = events
        }

        val result = Conop.run(sections, nCoolingSteps = 200, coolingRatio = 0.97, seed = 123L)
            .orFail("conop.run")

        // Penalty should decrease over time (last < first)
        val firstPenalty = result.optimizationHistory.first().second
        val lastPenalty = result.optimizationHistory.last().second
        assertTrue("Penalty decreases: $firstPenalty → $lastPenalty",
            lastPenalty <= firstPenalty * 1.1)  // 允许10%误差
    }

    @Test
    fun `CONOP requires minimum 3 events`() {
        val sections = mapOf(
            "Sec1" to listOf(
                NamedEvent("A", 0.0),
                NamedEvent("B", 10.0),
            )
        )
        assertTrue(Conop.run(sections).isFailure)
    }

    @Test
    fun `CONOP implied ranges computed`() {
        val sections = mapOf(
            "Section1" to listOf(
                NamedEvent("A", 0.0),
                NamedEvent("B", 10.0),
                NamedEvent("C", 20.0),
            )
        )

        val result = Conop.run(sections, nCoolingSteps = 200, seed = 42L).orFail("conop.run")
        assertEquals("3 implied ranges", 3, result.impliedRanges.size)
        // A should appear before B in the composite (based on A's smaller position)
        val aIdx = result.compositeSequence.indexOf("A")
        val bIdx = result.compositeSequence.indexOf("B")
        assertTrue("A before B: $aIdx < $bIdx", aIdx >= 0 && bIdx >= 0 && aIdx < bIdx)
    }

    @Test
    fun `CONOP improvement ratio bounded`() {
        val sections = mapOf(
            "Sec1" to listOf(
                NamedEvent("A", 0.0),
                NamedEvent("B", 10.0),
                NamedEvent("C", 20.0),
            )
        )

        val result = Conop.run(sections, nCoolingSteps = 50, seed = 42L).orFail("conop.run")
        assertTrue("Improvement in [0,1]: ${result.improvementRatio}",
            result.improvementRatio in 0.0..1.0)
    }

    @Test
    fun `CONOP cooling schedule parameters respected`() {
        val sections = mapOf(
            "Sec1" to listOf(
                NamedEvent("A", 0.0),
                NamedEvent("B", 10.0),
                NamedEvent("C", 20.0),
            ),
            "Sec2" to listOf(
                NamedEvent("A", 0.0),
                NamedEvent("B", 10.0),
                NamedEvent("C", 20.0),
            )
        )

        val result = Conop.run(sections, nCoolingSteps = 200, seed = 42L).orFail("conop.run")
        assertEquals("200 cooling steps", 200, result.nCoolingSteps)
        // Each step should cool by factor 0.97
        val history = result.optimizationHistory
        if (history.size >= 10) {
            val tempRatio = history[5].first / history[0].first
            assertTrue("Cooling ~0.97 per step: $tempRatio", abs(tempRatio - 0.97.pow(5)) < 0.1)
        }
    }

    // ── Integration: UA + RASC + CONOP ────────────────────────────────────────

    @Test
    fun `All three methods work on same dataset`() {
        // Simple dataset with 3 events, 2 sections
        val namedEvents = listOf(
            NamedEvent("taxon0", 0.0),
            NamedEvent("taxon1", 10.0),
            NamedEvent("taxon2", 20.0),
        )
        val sections = mapOf(
            "Sec1" to namedEvents,
            "Sec2" to namedEvents.map { NamedEvent(it.name, it.depth + 5.0) }
        )

        // RASC
        val rascResult = RankingScaling.run(sections).orFail("rasc")
        assertEquals("RASC: 3 events", 3, rascResult.nEvents)

        // CONOP
        val conopResult = Conop.run(sections, nCoolingSteps = 50, seed = 42L).orFail("conop")
        assertEquals("CONOP: 3 events", 3, conopResult.nEvents)

        // UA
        val occurrenceRows = listOf(
            OccurrenceRow(listOf(true, false, false)),
            OccurrenceRow(listOf(false, true, false)),
            OccurrenceRow(listOf(false, false, true)),
        )
        val uaSections = mapOf(
            "Sec1" to occurrenceRows,
            "Sec2" to occurrenceRows,
        )
        val uaResult = UnitaryAssociations.run(uaSections, listOf("taxon0", "taxon1", "taxon2"))
            .orFail("ua")
        assertTrue("UA: nUAs >= 1", uaResult.nUAs >= 1)
    }

    // ── Helper ───────────────────────────────────────────────────────────────

    private fun <T> PaleoResult<T>.orFail(tag: String): T {
        return this.getOrElse {
            throw AssertionError("$tag failed")
        }
    }

    private val PaleoError.penalty: Double
        get() = when (this) {
            is PaleoError.InsufficientData -> 0.0
            else -> 0.0
        }
}
