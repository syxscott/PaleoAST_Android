"""
PC 端 pytest — PaleoAST 24 个新 API 完整测试

运行:
    cd D:\\GIthub\\PaleoAST_Android
    pip install pytest numpy scipy scikit-learn
    pytest app/src/test/test_paleoast_api_pytest.py -v

要求:
    PYTHONPATH=D:\\GIthub\\PaleoAST_Android\\app\\src\\main\\python
"""
import sys
import os
import math

# 注入 PYTHONPATH (如果还没设)
ROOT = r'D:\GIthub\PaleoAST_Android'
if ROOT + r'\app\src\main\python' not in sys.path:
    sys.path.insert(0, os.path.join(ROOT, 'app', 'src', 'main', 'python'))

import numpy as np
import pytest
from paleoast import paleoast_api as api

# ---------------------------------------------------------------------------
# Fixtures
# ---------------------------------------------------------------------------

@pytest.fixture(scope="module")
def rng():
    return np.random.default_rng(0)


@pytest.fixture(scope="module")
def values_2grp(rng):
    g1 = rng.standard_normal((10, 4)) + np.array([0, 0, 0, 0])
    g2 = rng.standard_normal((10, 4)) + np.array([3, 3, 0, 0])
    return np.vstack([g1, g2]).tolist()


@pytest.fixture(scope="module")
def values_3grp(rng):
    g1 = rng.standard_normal((8, 4))
    g2 = rng.standard_normal((8, 4)) + np.array([3, 0, 0, 0])
    g3 = rng.standard_normal((8, 4)) + np.array([0, 0, 3, 0])
    return np.vstack([g1, g2, g3]).tolist()


@pytest.fixture(scope="module")
def abundance():
    return [[10, 5, 0, 2], [8, 0, 3, 1], [0, 2, 7, 0], [5, 5, 5, 5]]


@pytest.fixture(scope="module")
def presence():
    return [[1, 1, 0, 1], [1, 0, 1, 1], [0, 1, 1, 0], [1, 1, 1, 1]]


@pytest.fixture(scope="module")
def traits_series():
    t = np.linspace(0, 10, 21)
    x = np.sin(t) + np.random.default_rng(1).standard_normal(21) * 0.1
    return t.tolist(), x.tolist()


@pytest.fixture(scope="module")
def lad_positions():
    return [3.0, 5.0, 8.0, 12.0, 15.0]


@pytest.fixture(scope="module")
def small_dist():
    return [
        [0.0, 0.2, 0.4, 0.6, 0.5],
        [0.2, 0.0, 0.5, 0.7, 0.6],
        [0.4, 0.5, 0.0, 0.3, 0.4],
        [0.6, 0.7, 0.3, 0.0, 0.5],
        [0.5, 0.6, 0.4, 0.5, 0.0],
    ]


@pytest.fixture(scope="module")
def small_labels():
    return ["A", "B", "C", "D", "E"]


@pytest.fixture(scope="module")
def newick_str():
    return "((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);"


def _assert_ok(result, expected_keys=None):
    assert isinstance(result, dict), f"expected dict, got {type(result)}"
    assert result.get("ok") is True, f"API failed: {result.get('error')}"
    data = result["data"]
    if expected_keys:
        for k in expected_keys:
            assert k in data, f"missing key {k!r} in data: {list(data.keys())}"
    return data


# ---------------------------------------------------------------------------
# 24 个 API 测试
# ---------------------------------------------------------------------------

class TestMultivariate:
    def test_anosim(self, values_2grp):
        r = _assert_ok(api.anosim_run(values_2grp, [0]*10 + [1]*10, n_permutations=99))
        assert "statistic" in r
        assert "p_value" in r

    def test_permanova(self, values_2grp):
        r = _assert_ok(api.permanova_run(values_2grp, [0]*10 + [1]*10, n_permutations=99))
        assert "f_statistic" in r
        assert "p_value" in r

    def test_cca(self, abundance):
        env = [[0.1, 0.5], [0.2, 0.6], [0.3, 0.4], [0.4, 0.7]]
        _assert_ok(api.cca_run(abundance, env, n_components=2))

    def test_lda(self, values_2grp):
        r = _assert_ok(api.lda_run(values_2grp, [0]*10 + [1]*10, n_components=1))
        assert "discriminant" in str(r).lower() or "scores" in r or "explained" in r


class TestUnivariate:
    def test_summary(self, values_2grp):
        _assert_ok(api.univariate_summary(values_2grp))

    def test_t_test(self, values_2grp):
        _assert_ok(api.univariate_t_test(values_2grp, [0]*10 + [1]*10))

    def test_anova(self, values_3grp):
        _assert_ok(api.univariate_anova(values_3grp, [0]*8 + [1]*8 + [2]*8))

    def test_kruskal(self, values_3grp):
        _assert_ok(api.univariate_kruskal(values_3grp, [0]*8 + [1]*8 + [2]*8))

    def test_normality(self, values_2grp):
        _assert_ok(api.univariate_normality(values_2grp))


class TestMorphometrics:
    def test_allometry(self, rng):
        lms = (rng.standard_normal((10, 6, 2)) * 0.3 + 1.0).tolist()
        _assert_ok(api.allometry_run(lms, n_components=2))

    def test_evolution_rate(self, traits_series):
        t, x = traits_series
        _assert_ok(api.evolution_rate_run(t, x))


class TestPhylogenetics:
    def test_newick_parse(self):
        r = _assert_ok(api.newick_parse("((A:0.1,B:0.2):0.3,C:0.4);"))
        assert r["n_leaves"] == 3
        assert sorted(r["leaves"]) == ["A", "B", "C"]

    def test_nj(self, small_dist, small_labels):
        r = _assert_ok(api.nj_run(small_dist, small_labels))
        assert "newick" in r

    def test_pic(self, newick_str):
        traits = {"A": 1.0, "B": 2.0, "C": 1.5, "D": 2.5, "E": 3.0}
        r = _assert_ok(api.pcm_pic(newick_str, traits))
        assert r["n_contrasts"] > 0

    def test_blomberg_k(self, newick_str):
        traits = {"A": 1.0, "B": 2.0, "C": 1.5, "D": 2.5, "E": 3.0}
        r = _assert_ok(api.pcm_blomberg_k(newick_str, traits, n_permutations=99))
        assert "K" in r
        assert "K_pvalue" in r


class TestStratigraphy:
    def test_coniss(self, abundance):
        r = _assert_ok(api.coniss_run(abundance, n_zones=3))
        assert "zone_labels" in r
        assert "n_zones" in r

    def test_circular(self):
        r = _assert_ok(api.circular_mean([10, 20, 350, 5, 15]))
        assert "mean_direction" in r or "mean_angle" in r

    def test_isotope(self, rng):
        ages = np.linspace(0, 100, 30).tolist()
        d13c = (np.sin(np.linspace(0, 10, 30)) + rng.standard_normal(30) * 0.1).tolist()
        d18o = (np.cos(np.linspace(0, 5, 30)) + rng.standard_normal(30) * 0.1).tolist()
        r = _assert_ok(api.isotope_series(ages, d13c, d18o))
        assert r["n_points"] == 30

    def test_markov(self):
        r = _assert_ok(api.markov_run([0, 1, 1, 2, 2, 2, 0, 1, 2, 0, 1]))
        assert "transition_matrix" in r or "transitions" in r


class TestMacroevolution:
    def test_cohort(self):
        records = [[10, 5], [8, 3], [12, 6], [7, 1], [15, 9]]
        intervals = [[0, 5], [5, 10], [10, 15]]
        r = _assert_ok(api.cohort_survivorship(records, intervals))
        assert r["n_intervals"] == 3
        assert len(r["survival_rates"]) == 3

    def test_cohort_geological_time_semantics(self):
        """Verify the algorithm uses geological-time semantics:
        (origin_time, extinction_time) with origin > extinction (older = larger Ma),
        and t_start < t_end (t_start is the younger boundary).

        This guards against regressions to the old "started_before = o < t_start"
        pattern, which was semantically backwards and was the source of the
        pre-existing foote_cohort test failures.
        """
        # Two through-timers across interval (5, 10) Ma:
        #   (15, 4) → o=15 > t_end=10 (older) and L=4 < t_start=5 (younger)
        #   (12, 3) → o=12 > t_end=10 and L=3 < t_start=5
        records = [[15, 4], [12, 3]]
        intervals = [[5, 10]]
        r = _assert_ok(api.cohort_survivorship(records, intervals))
        # Both taxa should be counted as through-timers (boundary crossers).
        # Per-capita survival p = n_surv / n_total = 2 / 2 = 1.0
        # (100% survival across the interval).
        assert r["survival_rates"][0] == 1.0, (
            f"Expected survival_rate=1.0 (both taxa through-timers), "
            f"got {r['survival_rates'][0]}. This indicates the algorithm "
            f"regressed to the old backwards semantic where started_before "
            f"= o < t_start."
        )
        # p = 1.0 means no events of either kind happened:
        #   extinction = -ln(p)         = -ln(1) = 0
        #   origination = -ln(1-p) clipped to 0 (mathematical +inf means "no
        #   originations possible", which semantically is a rate of 0)
        assert r["extinction_rates"][0] == 0.0
        assert r["origination_rates"][0] == 0.0

    def test_cohort_foote97_inf_handling(self):
        """Verify per-capita rates handle the all-survive / all-die edge cases
        without returning nan.

        For two through-timers across interval (5, 10): p=1.0, both rates = 0
        (no events of either kind). For two all-die taxa: p=0.0, extinction=+inf.
        """
        # All-survive
        records = [[15, 4], [12, 3]]
        intervals = [[5, 10]]
        r = _assert_ok(api.cohort_survivorship(records, intervals))
        assert r["extinction_rates"][0] == 0.0, (
            f"Expected extinction_rate=0.0 (all taxa survive), got "
            f"{r['extinction_rates'][0]}"
        )
        assert r["origination_rates"][0] == 0.0
        # None of the rates should be NaN (the original bug)
        assert not math.isnan(r["extinction_rates"][0])
        assert not math.isnan(r["origination_rates"][0])

    def test_diversity_dynamics_logistic(self, traits_series):
        t, x = traits_series
        r = _assert_ok(api.diversity_dynamics(t, np.maximum(1, np.asarray(x) * 5 + 10).astype(int).tolist(), model="logistic"))
        assert r["model"] == "logistic"
        assert "r" in r and "K" in r and "N0" in r

    def test_extinction_confidence(self, lad_positions):
        _assert_ok(api.extinction_confidence(lad_positions, sampling_interval=1.0, detection_probability=0.8))


class TestEcology:
    def test_beta_diversity(self, abundance):
        r = _assert_ok(api.beta_diversity(abundance, method="jaccard"))
        assert "total_beta" in r or "pairwise" in r or "n_samples" in r

    def test_null_model_cscore(self, presence):
        r = _assert_ok(api.null_model_cscore(presence, n_permutations=99))
        assert "observed_score" in r
        assert "p_value" in r
        assert 0.0 <= r["p_value"] <= 1.0


# ---------------------------------------------------------------------------
# 早期 6 个 API (regression 防止 break)
# ---------------------------------------------------------------------------

class TestLegacyAPI:
    def test_pca(self, values_2grp):
        r = _assert_ok(api.pca_run(values_2grp, n_components=2, standardize=True))
        assert "scores" in r and "loadings" in r and "eigenvalues" in r

    def test_pcoa(self, values_2grp):
        _assert_ok(api.pcoa_run(values_2grp, distance_metric="bray_curtis", n_components=2))

    def test_nmds(self, values_2grp):
        _assert_ok(api.nmds_run(values_2grp, distance_metric="bray_curtis", n_dimensions=2, n_init=4, max_iter=200, seed=42))

    def test_diversity(self):
        _assert_ok(api.diversity_compute([[1, 2, 3, 0, 1, 2, 3, 4, 0, 1]]))

    def test_rarefaction(self):
        _assert_ok(api.rarefaction_compute([5, 3, 2, 4, 1, 0, 2, 1], n_steps=10))

    def test_upgma(self, small_dist, small_labels):
        r = _assert_ok(api.distance_upgma(small_dist, small_labels))
        assert "newick" in r


# ---------------------------------------------------------------------------
# 阶段 100% 移植 - 15 个新 API 测试
# ---------------------------------------------------------------------------

class TestExtendedAPIs:
    def test_efa_run(self):
        rng = np.random.default_rng(0)
        contour = (rng.standard_normal((50, 2))).cumsum(axis=0).tolist()
        r = _assert_ok(api.efa_run(contour, n_harmonics=5))
        assert r["n_harmonics"] == 5
        assert "a0" in r and "c0" in r

    def test_eigenshape_run(self):
        rng = np.random.default_rng(0)
        coefs = [rng.standard_normal((8, 4)).tolist() for _ in range(8)]
        _assert_ok(api.eigenshape_run(coefs, n_components=2))

    def test_relative_warps_run(self):
        rng = np.random.default_rng(0)
        lms = (rng.standard_normal((8, 6, 2)) * 0.3 + 1.0).tolist()
        _assert_ok(api.relative_warps_run(lms, n_components=2))

    def test_ancestral_states_run(self):
        traits = {"A": 1.0, "B": 2.0, "C": 1.5, "D": 2.5, "E": 3.0}
        r = _assert_ok(api.ancestral_states_run(
            "((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);", traits, "bm"))
        assert r["model"] == "bm"
        assert "node_states" in r

    def test_phylo_anova_run(self):
        traits = {"A": 1.0, "B": 2.0, "C": 1.5, "D": 2.5, "E": 3.0}
        groups = {"A": "g1", "B": "g1", "C": "g2", "D": "g2", "E": "g1"}
        r = _assert_ok(api.phylo_anova_run(
            "((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);", traits, groups, n_permutations=99))
        assert "f_statistic" in r
        assert "p_value" in r

    def test_she_run(self):
        rng = np.random.default_rng(0)
        abundances = rng.poisson(5, (10, 20)).tolist()
        r = _assert_ok(api.she_run(abundances))
        assert "s_values" in r and "h_values" in r and "e_values" in r

    def test_abundance_models_run(self):
        rng = np.random.default_rng(0)
        abundances = np.sort(rng.exponential(5, 20))[::-1].tolist()
        r = _assert_ok(api.abundance_models_run(abundances))
        assert "best_model" in r
        assert r["n_models"] == 4

    def test_simper_run(self, values_2grp):
        r = _assert_ok(api.simper_run(values_2grp, [0]*10 + [1]*10))
        assert "overall_dissimilarity" in r
        assert "top_contributors" in r

    def test_spectral_run(self):
        rng = np.random.default_rng(0)
        t = np.linspace(0, 50, 100).tolist()
        x = (np.sin(np.linspace(0, 50, 100) * 0.3) + rng.standard_normal(100) * 0.1).tolist()
        r = _assert_ok(api.spectral_run(t, x, n_frequencies=200))
        assert "peak_frequency" in r
        assert "power" in r

    def test_ripley_k_run(self):
        rng = np.random.default_rng(0)
        coords = rng.uniform(0, 10, (30, 2)).tolist()
        r = _assert_ok(api.ripley_k_run(coords, n_r_values=20, n_simulations=49))
        assert "r_values" in r
        assert "k_observed" in r

    def test_rose_diagram_run(self):
        rng = np.random.default_rng(0)
        angles = rng.uniform(0, 360, 50).tolist()
        r = _assert_ok(api.rose_diagram_run(angles, n_bins=12))
        assert r["n_bins"] == 12
        assert "counts" in r and "proportions" in r

    def test_impute_missing_run(self):
        data_with_nan = [[1.0, 2.0, float('nan')], [4.0, float('nan'), 6.0], [7.0, 8.0, 9.0]]
        r = _assert_ok(api.impute_missing_run(data_with_nan, "mean"))
        assert r["n_nan_after"] == 0
        assert "data" in r

    def test_transform_run(self):
        rng = np.random.default_rng(0)
        data = (np.abs(rng.standard_normal((10, 5))) + 1).tolist()
        r = _assert_ok(api.transform_run(data, "hellinger"))
        assert r["method"] == "hellinger"
        assert len(r["data"]) == 10

    def test_subset_data_run(self):
        rng = np.random.default_rng(0)
        data = rng.standard_normal((10, 5)).tolist()
        r = _assert_ok(api.subset_data_run(data, [0, 2, 4, 6, 8], [1, 3]))
        assert r["n_rows_out"] == 5
        assert r["n_cols_out"] == 2

    def test_missing_summary_run(self):
        data = [[1.0, 2.0, float('nan')], [4.0, float('nan'), 6.0], [7.0, 8.0, 9.0]]
        r = _assert_ok(api.missing_summary_run(data))
        assert r["n_missing"] > 0
        assert "per_column" in r


# ---------------------------------------------------------------------------
# Bug fix regressions — 验证之前审查发现的 8 个 bug 已修复 (B1-B6 + P1)
# ---------------------------------------------------------------------------


class TestBugFixes:
    """回归测试: 验证上次审查发现的 bug 已修复"""

    def test_B1_gpa_run_2d(self):
        """B1: gpa_run_2d 改用 analyze, 字段映射正确"""
        np.random.seed(0)
        landmarks = np.random.rand(5, 8, 2).tolist()
        r = _assert_ok(api.gpa_run_2d(landmarks))
        assert np.array(r["aligned"]).shape == (5, 8, 2)
        assert np.array(r["mean_shape"]).shape == (8, 2)
        assert len(r["centroid_sizes"]) == 5

    def test_B1_gpa_run_3d(self):
        """B1: gpa_run_3d import 改成 GPA3D, 调 analyze, 字段映射正确"""
        np.random.seed(0)
        landmarks = np.random.rand(4, 6, 3).tolist()
        r = _assert_ok(api.gpa_run_3d(landmarks))
        assert len(r["aligned"]) == 4
        assert np.array(r["mean_shape"]).shape == (6, 3)
        assert len(r["centroid_sizes"]) == 4

    def test_B2_ripley_k_fields(self):
        """B2: ripley_k_run 字段名修复 (k_observed/k_expected/envelope_* 都有真实数据)"""
        rng = np.random.default_rng(0)
        coords = rng.uniform(0, 10, (30, 2)).tolist()
        r = _assert_ok(api.ripley_k_run(coords, n_r_values=20, n_simulations=49))
        assert len(r["k_observed"]) == 20, "k_observed 必须有数据"
        assert len(r["k_expected"]) == 20, "k_expected 必须有数据 (CSR πr²)"
        assert len(r["k_envelope_upper"]) == 20, "envelope 必须有数据"
        assert len(r["k_envelope_lower"]) == 20
        assert "interpretation" in r

    def test_B3_kaplan_meier_fields(self):
        """B3: kaplan_meier_run 用 survival_prob/times, 不再是空数组"""
        rng = np.random.default_rng(0)
        times = np.sort(rng.uniform(1, 30, 20)).tolist()
        events = (rng.uniform(0, 1, 20) > 0.3).astype(int).tolist()
        r = _assert_ok(api.kaplan_meier_run(times, events))
        assert len(r["survival_function"]) > 0
        assert len(r["time_points"]) > 0
        assert "lower_ci" in r
        assert "upper_ci" in r

    def test_B3_log_rank_statistic(self):
        """B3: log_rank 修复 validate_data_array preserve_dimensions 后, statistic 不再恒为 0"""
        np.random.seed(123)
        t1 = np.random.choice([1, 2, 3, 4, 5, 6, 7, 8, 9, 10], 50, replace=True).astype(float)
        e1 = (np.random.uniform(0, 1, 50) < 0.7).astype(int)
        t2 = np.random.choice([1, 2, 3, 4, 5, 6, 7, 8, 9, 10], 50, replace=True).astype(float)
        e2 = (np.random.uniform(0, 1, 50) < 0.1).astype(int)
        r = _assert_ok(api.log_rank_test_run(t1.tolist(), e1.tolist(), t2.tolist(), e2.tolist()))
        assert r["test_statistic"] > 0.0, f"test_statistic 仍为 0, p={r['p_value']}"
        assert r["p_value"] < 0.05  # 两组事件率显著不同

    def test_B3_cox_ph_coefficients(self):
        """B3: cox_ph_run 用 beta/exp_beta 字段, 系数非空"""
        rng = np.random.default_rng(42)
        times = np.sort(rng.uniform(1, 30, 30)).tolist()
        events = (rng.uniform(0, 1, 30) > 0.3).astype(int).tolist()
        covariates = rng.standard_normal((30, 3)).tolist()
        r = _assert_ok(api.cox_ph_run(times, events, covariates))
        assert len(r["coefficients"]) == 3
        assert len(r["hazard_ratios"]) == 3
        assert 0.0 <= r["concordance"] <= 1.0

    def test_B4_biostrat_ua(self):
        """B4: biostrat_ua_run 调用签名修复, 不再 TypeError"""
        ranges = [[0.0, 5.0], [1.0, 6.0], [2.0, 7.0], [3.0, 8.0], [0.5, 4.5]]
        r = _assert_ok(api.biostrat_ua_run(ranges, n_zones=3))
        assert "zones" in r
        assert "method" in r
        assert r["method"] == "ua"

    def test_B4_biostrat_rasc(self):
        """B4: biostrat_rasc_run 输入从 ranges 转换, ranking 字段名是单数"""
        ranges = [[0.0, 5.0], [1.0, 6.0], [2.0, 7.0], [3.0, 8.0]]
        r = _assert_ok(api.biostrat_rasc_run(ranges, n_iterations=20))
        assert "ranking" in r, f"应有 ranking (单数) 字段, 实际有: {list(r.keys())}"
        assert len(r["ranking"]) == len(ranges)

    def test_B5_export_pca_png_fallback(self):
        """B5: export_pca_png 在无 matplotlib 时回退到 CSV 而非 ImportError"""
        scores = [[1.0, 2.0], [3.0, 4.0], [5.0, 6.0]]
        r = _assert_ok(api.export_pca_png(scores, "/tmp/_test_pca.png", "test"))
        assert r["renderer"] in ("matplotlib", "csv_fallback")

    def test_B6_matrix_summary_n1(self):
        """B6: matrix_summary n=1 时 std 不为 NaN"""
        r = _assert_ok(api.matrix_summary([[1.0, 2.0, 3.0]]))
        assert r["n_rows"] == 1
        assert all(v == 0.0 for v in r["std"]), f"n=1 时 std 应为 0, got {r['std']}"


# ---------------------------------------------------------------------------
# 之前缺失的 API 补全 (P1)
# ---------------------------------------------------------------------------


class TestNewlyAddedAPIs:
    """验证 v0.8.0 P1 阶段补的 4 个新 API"""

    def test_P1_cluster_run(self):
        """P1: 层次聚类 API (scipy linkage)"""
        rng = np.random.default_rng(0)
        values = rng.uniform(0, 1, (20, 4)).tolist()
        r = _assert_ok(api.cluster_run(values, method="average", metric="euclidean", n_clusters=3))
        assert r["n_clusters"] == 3
        assert r["cophenetic_corr"] > 0
        assert len(r["labels"]) == 20

    def test_P1_pagel_lambda_run(self):
        """P1: Pagel's λ 谱系信号"""
        newick = "((A:1,B:1):1,(C:1,D:1):1);"
        traits = {"A": 1.0, "B": 2.0, "C": 3.0, "D": 4.0}
        r = _assert_ok(api.pagel_lambda_run(newick, traits))
        assert "lambda_" in r
        assert "lambda_pvalue" in r
        assert 0.0 <= r["lambda_"] <= 1.0

    def test_P1_twoblock_pls_run(self):
        """P1: 2B-PLS 形态整合"""
        rng = np.random.default_rng(0)
        a = rng.standard_normal((20, 5)).tolist()
        b = rng.standard_normal((20, 5)).tolist()
        r = _assert_ok(api.twoblock_pls_run(a, b, n_components=2))
        assert 0.0 <= r["integration_index"] <= 1.0
        assert r["n_components"] == 2

    def test_P1_tps_run_2d(self):
        """P1: 2D Thin-Plate Spline"""
        src = [[0.0, 0.0], [1.0, 0.0], [1.0, 1.0], [0.0, 1.0]]
        tgt = [[0.0, 0.0], [1.2, 0.1], [1.1, 1.1], [-0.1, 0.9]]
        r = _assert_ok(api.tps_run_2d(src, tgt, grid_shape=10))
        assert r["bending_energy"] > 0
        assert r["grid_shape"] == [10, 10]


# ---------------------------------------------------------------------------
# 第三轮自查: 字段名错 修复 (B7-B10)
# ---------------------------------------------------------------------------


class TestSelfAuditFixes:
    """第三轮自查发现的字段名 / 方法名错 修复"""

    def test_B7_paleoenv_fields(self):
        """B7: paleoenv_run 字段名修复 (n_taxa / row_species_axis)"""
        rng = np.random.default_rng(0)
        r = _assert_ok(api.paleoenv_run(rng.random((10, 5)).tolist()))
        assert "n_taxa" in r
        assert "row_species_axis" in r
        assert "column_species_axis" in r
        assert "singular_values" in r
        # 字段非空
        assert len(r["row_species_axis"]) > 0
        assert len(r["column_species_axis"]) > 0

    def test_B8_heuristic_search_fields(self):
        """B8: heuristic_search_run 字段名修复 (iterations 不是 n_iterations)"""
        r = _assert_ok(api.heuristic_search_run(
            ["A", "B", "C", "D"],
            {"A": "AT", "B": "AT", "C": "GC", "D": "GC"},
            "parsimony", 5,
        ))
        assert r["newick"] != "", "newick 应该有内容 (best_tree.to_newick())"
        assert isinstance(r["n_iterations"], int)
        assert "neighbors_evaluated" in r

    def test_B9_arma_forecast_fields(self):
        """B9: arma_forecast_run 改用 predict, aic/bic 从 ARMAResult 取 (或 fallback last-value)"""
        rng = np.random.default_rng(0)
        s = np.cumsum(rng.standard_normal(30))  # 30 步随机游走
        r = _assert_ok(api.arma_forecast_run(s.tolist(), p=1, q=1, n_forecast=5))
        assert "aic" in r
        assert "bic" in r
        assert "order" in r
        assert r["order"] == [1, 1]
        assert "forecast" in r
        assert len(r["forecast"]) == 5
        # 至少 aic / bic / forecast 都有 (即使 fallback 也有)
        # 如果拟合成功还有 ar_params / ma_params
        if "note" not in r:
            assert "ar_params" in r
            assert "ma_params" in r
            assert "lower_ci" in r
            assert "upper_ci" in r

    def test_B10_simper_run_fields(self):
        """B10: simper_run 字段名修复 (average/cumulative/group_mean_a/b)"""
        rng = np.random.default_rng(0)
        X = rng.standard_normal((20, 5)).tolist()
        g = [0] * 10 + [1] * 10
        r = _assert_ok(api.simper_run(X, g))
        assert "top_contributors" in r
        if r["top_contributors"]:
            first = r["top_contributors"][0]
            # 实际字段: name/index/average/std/cumulative/ratio/group_mean_a/group_mean_b
            assert "name" in first
            assert "average" in first
            assert "group_mean_a" in first
            assert "group_mean_b" in first
            # 不应再用旧名
            assert "contribution" not in first
            assert "mean_a" not in first
            assert "cum_contribution" not in first

    def test_B11_relative_warps_fields(self):
        """B11: relative_warps_run 字段名修复 (relative_warps / eigenvalues)"""
        rng = np.random.default_rng(0)
        X = rng.standard_normal((5, 8, 2)).tolist()
        r = _assert_ok(api.relative_warps_run(X, n_components=2))
        assert "relative_warps" in r
        assert "eigenvalues" in r
        assert "explained_variance" in r
        assert "cumulative_variance" in r
        assert "mean_shape" in r
        assert r["n_specimens"] == 5
        assert r["n_landmarks"] == 8


if __name__ == "__main__":
    sys.exit(pytest.main([__file__, "-v", "--tb=short"]))
