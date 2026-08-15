package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * MacroEvolutionTest — FBD, Diversity dynamics, Extinction, Isotope, Allometry, EFA, Relative warps, Evolution rate, TWOBLOCK, Missing, Impute, Transform, Subset, SHE, Abundance, DTW, Paleoenv, Markov
 *
 * 验证基本不变量与公式正确性
 */
class MacroEvolutionTest {

    @Test
    fun fbd_returns_reasonable_params() {
        // Linear increase in occurrences
        val occs = listOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0)
        val r = Fbd.run(occs, nBins = 20).orFail("fbd")
        // All params are non-negative
        assertTrue("lambda >= 0: ${r.lambda}", r.lambda >= 0)
        assertTrue("mu >= 0: ${r.mu}", r.mu >= 0)
        assertTrue("psi >= 0: ${r.psi}", r.psi >= 0)
    }

    @Test
    fun fbd_empty_occurrences() {
        val r = Fbd.run(emptyList()).orFail("fbd")
        // Default values
        assertTrue(r.lambda >= 0)
    }

    @Test
    fun diversityDynamics_logistic_fit() {
        val times = listOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0)
        val diversities = listOf(1.0, 2.0, 4.0, 7.0, 9.0, 10.0)
        val r = DiversityDynamics.run(times, diversities, model = "logistic").orFail("diversity_dynamics")
        assertEquals("logistic", r.model)
        // R² should be in [0, 1]
        assertTrue("R² in [0,1]: ${r.rSquared}", r.rSquared in 0.0..1.0)
        // Fitted has same length
        assertEquals(diversities.size, r.fitted.size)
    }

    @Test
    fun diversityDynamics_exponential() {
        val r = DiversityDynamics.run(
            times = listOf(0.0, 1.0, 2.0, 3.0),
            diversities = listOf(1.0, 2.0, 4.0, 8.0),
            model = "exponential"
        ).orFail("diversity_dynamics")
        assertEquals("exponential", r.model)
        // For pure exponential (D = D0 * 2^t), R² should be 1
        assertTrue("R² high: ${r.rSquared}", r.rSquared > 0.9)
    }

    @Test
    fun diversityDynamics_too_few_returns_input() {
        val r = DiversityDynamics.run(
            times = listOf(0.0, 1.0),
            diversities = listOf(1.0, 2.0)
        ).orFail("diversity_dynamics")
        // n < 3 → return diversities as fitted
        assertEquals(listOf(1.0, 2.0), r.fitted)
    }

    @Test
    fun extinctionConfidence_returns_in_range() {
        val r = ExtinctionConfidence.run(listOf(1.0, 2.0, 3.0, 4.0, 5.0)).orFail("extinction")
        assertTrue("pe in [0,1]: ${r.pointEstimate}", r.pointEstimate in 0.0..1.0)
        // CI brackets point estimate
        assertTrue("ci_low <= pe: ${r.ciLower} <= ${r.pointEstimate}",
            r.ciLower <= r.pointEstimate + 1e-9)
    }

    @Test
    fun extinctionConfidence_empty() {
        val r = ExtinctionConfidence.run(emptyList()).orFail("extinction")
        assertEquals(0.0, r.pointEstimate, 0.0)
    }

    @Test
    fun isotopeSeries_trend_positive() {
        // Increasing values
        val r = IsotopeSeries.run(
            times = listOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0),
            values = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0)
        ).orFail("isotope")
        assertTrue("trend > 0: ${r.trend}", r.trend > 0.99 && r.trend < 1.01)
    }

    @Test
    fun isotopeSeries_empty() {
        val r = IsotopeSeries.run(emptyList(), emptyList()).orFail("isotope")
        assertEquals(0.0, r.mean, 0.0)
    }

    @Test
    fun allometry_log_log_fit() {
        val r = Allometry.run(
            x = listOf(1.0, 2.0, 3.0, 4.0, 5.0),
            y = listOf(2.0, 4.0, 8.0, 16.0, 32.0)
        ).orFail("allometry")
        // Pure power (y = 2 * 2^x): log2(y) = 1 + x * log2(2) = 1 + x
        // slope in log-log = exponent ≈ 2 (no, actually ≈ 2.32 because 2^x is exponential, not power)
        // For power y = a * x^b: log(y) = log(a) + b * log(x)
        // For y = 2x^2: log(y) = log(2) + 2*log(x), so b=2, a=2
        // Here y = 2^x is exponential → not a power law, slope varies
        // Just check we get a finite b
        assertTrue("b finite: ${r.b}", r.b.isFinite())
        assertTrue("R² in [0,1]: ${r.rSquared}", r.rSquared in 0.0..1.0)
    }

    @Test
    fun allometry_perfect_power_law() {
        // y = 2 * x^2
        val r = Allometry.run(
            x = listOf(1.0, 2.0, 3.0, 4.0, 5.0),
            y = listOf(2.0, 8.0, 18.0, 32.0, 50.0)
        ).orFail("allometry")
        // b = 2 exactly
        assertEquals(2.0, r.b, 1e-9)
        assertEquals(ln(2.0), r.a, 1e-9)
        // R² = 1
        assertTrue("R² ~ 1: ${r.rSquared}", abs(r.rSquared - 1.0) < 1e-9)
    }

    @Test
    fun efa_pca_subset() {
        // EFA is just PCA in this implementation
        val data = listOf(
            listOf(1.0, 2.0, 3.0),
            listOf(2.0, 3.0, 4.0),
            listOf(3.0, 4.0, 5.0),
            listOf(4.0, 5.0, 6.0)
        )
        val r = Efa.run(data, nFactors = 2).orFail("efa")
        assertEquals(2, r.nFactors)
        assertEquals(4, r.scores.size)
        for (s in r.scores) {
            assertEquals(2, s.size)
        }
    }

    @Test
    fun relativeWarps_pca_on_gpa() {
        val landmarks = listOf(
            listOf(0.0, 0.0, 1.0, 0.0, 1.0, 1.0, 0.0, 1.0),
            listOf(0.1, 0.0, 1.1, 0.0, 1.1, 1.0, 0.0, 1.0)
        )
        val r = RelativeWarps.run(landmarks, nWarps = 1).orFail("relative_warps.run")
        assertEquals(2, r.scores.size)
        for (s in r.scores) {
            assertEquals(1, s.size)
        }
    }

    @Test
    fun evolutionRate_computes_ratio() {
        val r = EvolutionRate.run(
            traits1 = listOf(1.0, 2.0, 3.0, 4.0),
            traits2 = listOf(1.0, 1.0, 1.0, 1.0),
            nPermutations = 99,
            seed = 42L
        ).orFail("evolution_rate")
        // rate2 = 0 (constant), ratio should be 0
        assertEquals(0.0, r.rate2, 1e-9)
        // rate1 = variance(traits1)
        assertEquals(5.0 / 3.0, r.rate1, 1e-9)  // var([1,2,3,4]) = 5/3
    }

    @Test
    fun twoBlockPls_returns_canonical_corr() {
        val x = listOf(
            listOf(1.0, 2.0),
            listOf(2.0, 3.0),
            listOf(3.0, 4.0),
            listOf(4.0, 5.0)
        )
        val y = listOf(
            listOf(2.0, 3.0),
            listOf(3.0, 4.0),
            listOf(4.0, 5.0),
            listOf(5.0, 6.0)
        )
        val r = TwoBlockPls.run(x, y).orFail("twoblock_pls")
        // Correlation in [-1, 1]
        assertTrue("corr in [-1,1]: ${r.correlation}", r.correlation in -1.0..1.0)
        // For perfectly collinear x,y, correlation ~ 1
        assertTrue("corr near 1: ${r.correlation}", r.correlation > 0.9)
    }

    @Test
    fun missingSummary_computes_per_column() {
        val data = listOf(
            listOf(1.0, Double.NaN),
            listOf(2.0, 3.0),
            listOf(Double.NaN, 5.0)
        )
        val r = MissingSummary.run(data).orFail("missing_summary")
        // Total 6 cells, 2 missing
        assertEquals(6, r.nTotal)
        assertEquals(2, r.nMissing)
        assertEquals(2.0 / 6.0, r.missingRate, 1e-9)
    }

    @Test
    fun missingSummary_empty_data() {
        val r = MissingSummary.run(emptyList()).orFail("missing_summary")
        assertEquals(0, r.nTotal)
    }

    @Test
    fun imputeMissing_mean_fills_nan() {
        val data = listOf(
            listOf(1.0, 10.0),
            listOf(2.0, Double.NaN),
            listOf(3.0, 30.0)
        )
        val r = ImputeMissing.run(data, method = "mean").orFail("impute_missing")
        // Column 1 mean = 2
        assertEquals(2.0, r.data[1][0], 1e-9)
        // Column 2 mean = 20
        assertEquals(20.0, r.data[1][1], 1e-9)
        assertEquals(1, r.nImputed)
    }

    @Test
    fun imputeMissing_median_fills_nan() {
        val data = listOf(
            listOf(1.0, 10.0),
            listOf(2.0, Double.NaN),
            listOf(3.0, 30.0)
        )
        val r = ImputeMissing.run(data, method = "median").orFail("impute_missing")
        // Median of [1, 2, 3] = 2
        assertEquals(2.0, r.data[1][0], 1e-9)
    }

    @Test
    fun imputeMissing_zero_fills_nan() {
        val data = listOf(
            listOf(1.0, 10.0),
            listOf(2.0, Double.NaN),
            listOf(3.0, 30.0)
        )
        val r = ImputeMissing.run(data, method = "zero").orFail("impute_missing")
        assertEquals(0.0, r.data[1][1], 1e-9)
    }

    @Test
    fun transform_zscore_standardizes() {
        val data = listOf(
            listOf(1.0, 10.0),
            listOf(2.0, 20.0),
            listOf(3.0, 30.0)
        )
        val r = Transform.run(data, method = "zscore").orFail("transform")
        // Each column should have mean ~ 0, std ~ 1
        for (j in 0 until 2) {
            val col = r.data.map { it[j] }
            val m = col.average()
            assertTrue("mean ~ 0: $m", abs(m) < 1e-9)
        }
    }

    @Test
    fun transform_center_subtracts_mean() {
        val data = listOf(
            listOf(1.0, 10.0),
            listOf(2.0, 20.0),
            listOf(3.0, 30.0)
        )
        val r = Transform.run(data, method = "center").orFail("transform")
        // Centered values
        assertEquals(-1.0, r.data[0][0], 1e-9)
        assertEquals(0.0, r.data[1][0], 1e-9)
        assertEquals(1.0, r.data[2][0], 1e-9)
    }

    @Test
    fun transform_log_natural_log() {
        val data = listOf(
            listOf(1.0, 10.0),
            listOf(2.0, 100.0)
        )
        val r = Transform.run(data, method = "log").orFail("transform")
        assertEquals(0.0, r.data[0][0], 1e-9)
        assertEquals(ln(2.0), r.data[1][0], 1e-9)
    }

    @Test
    fun subsetData_selects_rows_and_cols() {
        val data = listOf(
            listOf(1.0, 2.0, 3.0),
            listOf(4.0, 5.0, 6.0),
            listOf(7.0, 8.0, 9.0)
        )
        val r = SubsetData.run(data, rowIdx = listOf(0, 2), colIdx = listOf(0, 2)).orFail("subset_data")
        assertEquals(2, r.data.size)
        assertEquals(2, r.data[0].size)
        assertEquals(1.0, r.data[0][0], 1e-9)
        assertEquals(3.0, r.data[0][1], 1e-9)
        assertEquals(7.0, r.data[1][0], 1e-9)
        assertEquals(9.0, r.data[1][1], 1e-9)
    }

    @Test
    fun she_basic_calculation() {
        // 4 species, equal abundance → H = ln(4)
        val r = She.run(listOf(1.0, 1.0, 1.0, 1.0)).orFail("she")
        assertEquals(4, r.S)
        assertEquals(ln(4.0), r.H, 1e-9)
        assertEquals(1.0, r.E, 1e-9)  // Evenness = H / ln(S)
    }

    @Test
    fun she_empty() {
        val r = She.run(emptyList()).orFail("she")
        assertEquals(0, r.S)
        assertEquals(0.0, r.H, 0.0)
    }

    @Test
    fun abundanceModels_geometric_theta() {
        // θ = 1 - S/(N+S) where N=sum, S=#species
        val r = AbundanceModels.run(listOf(5.0, 3.0, 2.0)).orFail("abundance_models")
        // N=10, S=3
        // theta = 1 - 3/(10+3) = 1 - 3/13 = 10/13
        assertEquals(10.0 / 13.0, r.geometricTheta, 1e-9)
        // broken stick: 3 entries
        assertEquals(3, r.brokenStickFit.size)
        // Should be sorted descending
        val fit = r.brokenStickFit
        assertTrue("descending", fit[0] >= fit[1] - 1e-9)
    }

    @Test
    fun dtw_identical_sequences_zero_distance() {
        val a = listOf(1.0, 2.0, 3.0, 4.0, 5.0)
        val r = Dtw.run(a, a).orFail("dtw")
        assertEquals(0.0, r.distance, 1e-9)
    }

    @Test
    fun dtw_simple_case() {
        val a = listOf(1.0, 2.0, 3.0)
        val b = listOf(1.0, 2.0, 3.0, 4.0, 5.0)
        val r = Dtw.run(a, b).orFail("dtw")
        // Path should be non-empty
        assertTrue(r.path.isNotEmpty())
        // Distance should be positive
        assertTrue("distance > 0: ${r.distance}", r.distance > 0)
    }

    @Test
    fun paleoenv_finds_closest_analog() {
        val fossil = listOf(1.0, 2.0, 3.0)
        val modern = listOf(
            listOf(1.0, 2.0, 3.0),  // exact match → distance 0
            listOf(10.0, 10.0, 10.0),
            listOf(2.0, 3.0, 4.0)
        )
        val r = Paleoenv.run(fossil, modern).orFail("paleoenv")
        assertEquals(0, r.bestAnalog)
        assertEquals(0.0, r.bestDistance, 1e-9)
    }

    @Test
    fun markov_transition_matrix_rows_sum_to_one() {
        val r = Markov.run(listOf("A", "A", "B", "A", "B", "B", "A", "B")).orFail("markov")
        // Each row of transition matrix sums to 1
        for (row in r.transitionMatrix) {
            assertEquals(1.0, row.sum(), 1e-9)
        }
        // Stationary distribution sums to 1
        assertEquals(1.0, r.stationary.sum(), 1e-9)
        // All values in [0, 1]
        for (row in r.transitionMatrix) for (v in row) {
            assertTrue("v in [0,1]: $v", v in 0.0..1.0)
        }
    }
}
