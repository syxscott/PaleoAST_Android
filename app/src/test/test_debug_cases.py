import sys
sys.path.insert(0, r'D:\GIthub\PaleoAST_Android\app\src\main\python')
from paleoast import paleoast_api as api

cases = [
    ('univariate_summary empty', lambda: api.univariate_summary([])),
    ('pca with NaN', lambda: api.pca_run([[1.0, 2.0, float('nan')], [3.0, 4.0, 5.0]])),
    ('pca huge values', lambda: api.pca_run([[1e100, 1e100], [1e100, 1e100]])),
    ('pca tiny values', lambda: api.pca_run([[1e-100, 1e-100], [1e-100, 1e-100]])),
    ('univariate_t_test mismatch', lambda: api.univariate_t_test([[1.0, 2, 3, 4, 5], [10, 20, 30, 40, 50]], [0]*5 + [1]*5)),
    ('cca mismatched samples', lambda: api.cca_run([[1, 2, 3], [4, 5, 6]], [[1, 2], [3, 4]])),
    ('anosim mismatch', lambda: api.anosim_run([[1, 2, 3], [4, 5, 6]], [0, 0, 0, 1, 1, 1])),
    ('cohort 0 records', lambda: api.cohort_survivorship([], [[0, 5]])),
]
for name, fn in cases:
    r = fn()
    ok = r.get('ok', '?')
    if ok:
        data_keys = list(r.get('data', {}).keys())[:5]
        print(f'OK   {name}: keys={data_keys}')
    else:
        print(f'FAIL {name}: {r.get("error_type", "?")} {r.get("error", "?")[:200]}')
