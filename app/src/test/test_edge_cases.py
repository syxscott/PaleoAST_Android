"""
PC 深度边界测试 - 检查 50+ API 在异常输入下的行为
"""
import sys
sys.path.insert(0, r'D:\GIthub\PaleoAST_Android\app\src\main\python')
import numpy as np
from paleoast import paleoast_api as api


def run(name, fn, expected_keys=None, should_fail=False):
    try:
        r = fn()
        if not isinstance(r, dict) or 'ok' not in r:
            return (name, False, f"not dict: {type(r)}")
        if r.get('ok') and not should_fail:
            data = r.get('data', {})
            if expected_keys:
                missing = [k for k in expected_keys if k not in data]
                if missing:
                    return (name, False, f"missing keys: {missing}")
            return (name, True, "OK")
        elif not r.get('ok') and should_fail:
            return (name, True, f"expected fail: {r.get('error', '?')[:80]}")
        else:
            return (name, False, f"unexpected: {r.get('error', '?')[:200]}")
    except Exception as e:
        return (name, False, f"EXC: {type(e).__name__}: {str(e)[:200]}")


# (name, lambda, expected_keys or None, should_fail)
tests = [
    # ---- 1) empty input ----
    ("pca empty", lambda: api.pca_run([]), None, True),
    ("nmds empty", lambda: api.nmds_run([]), None, True),
    ("diversity empty", lambda: api.diversity_compute([]), None, True),
    ("univariate_summary empty", lambda: api.univariate_summary([]), None, True),

    # ---- 2) single row / single col ----
    ("pca 1x4", lambda: api.pca_run([[1.0, 2.0, 3.0, 4.0]]), None, True),
    ("univariate_summary 1x3", lambda: api.univariate_summary([[1.0, 2.0, 3.0]]), ['columns'], False),

    # ---- 3) NaN handling ----
    ("pca with NaN", lambda: api.pca_run([[1.0, 2.0, float('nan')], [3.0, 4.0, 5.0]]), None, True),
    ("impute with NaN", lambda: api.impute_missing_run([[1.0, float('nan')], [3.0, 4.0]], "mean"), None, False),
    ("transform with NaN", lambda: api.transform_run([[1.0, float('nan')], [3.0, 4.0]], "log10"), None, False),

    # ---- 4) Inf ----
    ("pca with Inf", lambda: api.pca_run([[1.0, float('inf')], [3.0, 4.0]]), None, True),

    # ---- 5) extreme values ----
    ("pca huge values", lambda: api.pca_run([[1e100, 1e100], [1e100, 1e100]]), None, True),
    ("pca tiny values", lambda: api.pca_run([[1e-100, 1e-100], [1e-100, 1e-100]]), None, True),

    # ---- 6) data types ----
    ("pca int input", lambda: api.pca_run([[1, 2, 3], [4, 5, 6]]), None, False),
    ("univariate_t_test 2 groups", lambda: api.univariate_t_test([[1.0, 2, 3, 4, 5], [10, 20, 30, 40, 50]], [0]*5 + [1]*5), None, False),

    # ---- 7) dimension mismatch ----
    ("cca mismatched samples", lambda: api.cca_run([[1, 2, 3], [4, 5, 6]], [[1, 2], [3, 4]]), None, True),
    ("phylo_anova trait mismatch", lambda: api.phylo_anova_run("((A,B),C);", {"A":1,"B":2,"C":3}, {"A":"g1","B":"g2","C":"g1"}), None, True),

    # ---- 8) numerical stability ----
    ("pca high cond (collinear)", lambda: api.pca_run([[1, 1.0001], [2, 2.0002], [3, 3.0003]]), None, False),
    ("nmds single group", lambda: api.nmds_run([[1, 2, 3], [4, 5, 6], [7, 8, 9]]), None, False),

    # ---- 9) mathematical correctness ----
    ("pca 4 samples", lambda: api.pca_run([[2, 3, 1, 4], [5, 6, 4, 2], [1, 2, 3, 5], [4, 5, 6, 1]]), None, False),
    ("nmds 2D grid", lambda: api.nmds_run([[0, 0], [1, 0], [0, 1], [1, 1]], n_dimensions=2), None, False),

    # ---- 10) ANOSIM edges ----
    ("anosim 2 groups", lambda: api.anosim_run([[1, 2, 3], [4, 5, 6]], [0, 0, 0, 1, 1, 1]), None, False),

    # ---- 11) Beta Div edges ----
    ("beta_diversity 2x2 all same", lambda: api.beta_diversity([[1, 1], [1, 1]]), None, False),
    ("beta_diversity 0 species", lambda: api.beta_diversity([[0, 0], [1, 1]]), None, False),

    # ---- 12) EFA edges ----
    ("efa closed square", lambda: api.efa_run([[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]), None, False),
    ("efa auto-close", lambda: api.efa_run([[0, 0], [1, 0], [1, 1]]), None, False),
    ("efa all zero", lambda: api.efa_run([[0, 0], [0, 0], [0, 0]]), None, True),

    # ---- 13) Cohort edges ----
    ("cohort 1 record", lambda: api.cohort_survivorship([[10, 5]], [[0, 5]]), None, False),
    ("cohort 0 records", lambda: api.cohort_survivorship([], [[0, 5]]), None, True),

    # ---- 14) Subset ----
    ("subset empty rows", lambda: api.subset_data_run([[1, 2], [3, 4]], [], None), None, False),
    ("subset out of range", lambda: api.subset_data_run([[1, 2], [3, 4]], [10], None), None, True),
]


pass_n = 0
fail_n = 0
failures = []
for entry in tests:
    name = entry[0]
    fn = entry[1]
    expected_keys = entry[2] if len(entry) > 2 else None
    should_fail = entry[3] if len(entry) > 3 else False
    n, ok, msg = run(name, fn, expected_keys=expected_keys, should_fail=should_fail)
    if ok:
        pass_n += 1
        print(f"  [OK]   {n}: {msg}")
    else:
        fail_n += 1
        print(f"  [FAIL] {n}: {msg}")
        failures.append((n, msg))

print()
print(f"=== Total: {pass_n} pass, {fail_n} fail ===")
if failures:
    print("\nFailures:")
    for n, msg in failures:
        print(f"  - {n}: {msg}")
