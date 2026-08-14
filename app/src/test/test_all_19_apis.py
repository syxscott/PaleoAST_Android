"""
PC 端 19 个新 API 完整测试
"""
import sys, os
sys.path.insert(0, r'D:\GIthub\PaleoAST_Android\app\src\main\python')

# Force UTF-8 on Windows
try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

import numpy as np
from paleoast import paleoast_api as api

# Build small synthetic datasets
np.random.seed(0)
n = 20

# Multivariate data (2 groups)
g1 = np.random.randn(10, 4) + np.array([0, 0, 0, 0])
g2 = np.random.randn(10, 4) + np.array([3, 3, 0, 0])
values_2grp = np.vstack([g1, g2])
groups_2grp = [0]*10 + [1]*10

# 3 groups for ANOVA/Kruskal
g3 = np.random.randn(8, 4) + np.array([0, 0, 2, 0])
values_3grp = np.vstack([g1[:8], g2[:8], g3])
groups_3grp = [0]*8 + [1]*8 + [2]*8

# Abundance / presence-absence
abundance = np.array([[10, 5, 0, 2], [8, 0, 3, 1], [0, 2, 7, 0], [5, 5, 5, 5]], dtype=float)
presence = (abundance > 0).astype(int)

# Stratigraphy
times = np.linspace(0, 10, 21)
traits = np.sin(times) + np.random.randn(21)*0.1
lad_positions = np.array([3.0, 5.0, 8.0, 12.0, 15.0])

# Distance matrix for phylogeny
labels = ["A", "B", "C", "D", "E"]
dist = np.array([
    [0.0, 0.2, 0.4, 0.6, 0.5],
    [0.2, 0.0, 0.5, 0.7, 0.6],
    [0.4, 0.5, 0.0, 0.3, 0.4],
    [0.6, 0.7, 0.3, 0.0, 0.5],
    [0.5, 0.6, 0.4, 0.5, 0.0],
])

# 3D landmarks for allometry (10 specimens, 6 landmarks, 2D)
landmarks_3d = np.random.randn(10, 6, 2) * 0.3 + 1.0

# Isotope
ages = np.linspace(0, 100, 30)
d13c = np.sin(ages/10) + np.random.randn(30)*0.1
d18o = np.cos(ages/15) + np.random.randn(30)*0.1

# Cohort: fossil records (origin, extinction), intervals (t_start, t_end)
fossil_records = [(10, 5), (8, 3), (12, 6), (7, 1), (15, 9)]
intervals = [(0, 5), (5, 10), (10, 15)]

tests = [
    ("anosim_run",         lambda: api.anosim_run(values_2grp, groups_2grp, n_permutations=99)),
    ("permanova_run",      lambda: api.permanova_run(values_2grp, groups_2grp, n_permutations=99)),
    ("cca_run",            lambda: api.cca_run(abundance, np.random.randn(4, 2))),
    ("lda_run",            lambda: api.lda_run(values_2grp, groups_2grp, n_components=1)),
    ("univariate_summary", lambda: api.univariate_summary(values_2grp)),
    ("univariate_t_test",  lambda: api.univariate_t_test(values_2grp, groups_2grp)),
    ("univariate_anova",   lambda: api.univariate_anova(values_3grp, groups_3grp)),
    ("univariate_kruskal", lambda: api.univariate_kruskal(values_3grp, groups_3grp)),
    ("univariate_normality", lambda: api.univariate_normality(values_2grp)),
    ("allometry_run",      lambda: api.allometry_run(landmarks_3d)),
    ("evolution_rate_run", lambda: api.evolution_rate_run(times, traits)),
    ("newick_parse",       lambda: api.newick_parse("((A:0.1,B:0.2):0.3,C:0.4);")),
    ("nj_run",             lambda: api.nj_run(dist, labels)),
    ("pcm_pic",            lambda: api.pcm_pic("((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);", {"A":1.0,"B":2.0,"C":1.5,"D":2.5,"E":3.0})),
    ("pcm_blomberg_k",     lambda: api.pcm_blomberg_k("((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);", {"A":1.0,"B":2.0,"C":1.5,"D":2.5,"E":3.0}, n_permutations=99)),
    ("coniss_run",         lambda: api.coniss_run(abundance, n_zones=3)),
    ("circular_mean",      lambda: api.circular_mean(np.array([10, 20, 350, 5, 15]))),
    ("isotope_series",     lambda: api.isotope_series(ages, d13c, d18o)),
    ("markov_run",         lambda: api.markov_run(np.array([0,1,1,2,2,2,0,1,2,0,1]))),
    ("cohort_survivorship",lambda: api.cohort_survivorship(fossil_records, intervals)),
    ("diversity_dynamics", lambda: api.diversity_dynamics(times, np.maximum(1, traits*5+10).astype(int))),
    ("extinction_confidence", lambda: api.extinction_confidence(lad_positions)),
    ("beta_diversity",     lambda: api.beta_diversity(abundance)),
    ("null_model_cscore",  lambda: api.null_model_cscore(presence, n_permutations=99)),
]

pass_n = 0
fail_n = 0
for name, fn in tests:
    try:
        r = fn()
        if isinstance(r, dict) and r.get("ok"):
            print(f"  [OK]   {name}")
            pass_n += 1
        else:
            err = r.get("error", "?") if isinstance(r, dict) else str(r)[:200]
            et = r.get("error_type", "?") if isinstance(r, dict) else "?"
            print(f"  [FAIL] {name}: [{et}] {err[:200]}")
            fail_n += 1
    except Exception as e:
        print(f"  [EXC]  {name}: {type(e).__name__}: {str(e)[:200]}")
        fail_n += 1

print()
print(f"=== Total: {pass_n} pass, {fail_n} fail ===")
sys.exit(0 if fail_n == 0 else 1)
