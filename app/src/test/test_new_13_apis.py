"""Quick test for 13 new API wrappers"""
import sys
sys.path.insert(0, r'D:\GIthub\PaleoAST_Android\app\src\main\python')
import numpy as np
np.random.seed(0)
from paleoast import paleoast_api as api

tests = [
    ('efa_run', lambda: api.efa_run(np.random.randn(50, 2).cumsum(axis=0))),
    ('eigenshape_run', lambda: api.eigenshape_run([np.random.randn(40) for _ in range(10)])),
    ('relative_warps_run', lambda: api.relative_warps_run(np.random.randn(8, 6, 2) * 0.3 + 1.0)),
    ('ancestral_states_run', lambda: api.ancestral_states_run('((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);', {'A':1.0,'B':2.0,'C':1.5,'D':2.5,'E':3.0}, 'bm')),
    ('phylo_anova_run', lambda: api.phylo_anova_run('((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);', {'A':1.0,'B':2.0,'C':1.5,'D':2.5,'E':3.0}, {'A':'g1','B':'g1','C':'g2','D':'g2','E':'g1'}, n_permutations=99)),
    ('she_run', lambda: api.she_run(np.random.poisson(5, 50))),
    ('abundance_models_run', lambda: api.abundance_models_run(np.sort(np.random.exponential(5, 20))[::-1])),
    ('simper_run', lambda: api.simper_run(np.random.randn(20, 5), [0]*10 + [1]*10)),
    ('spectral_run', lambda: api.spectral_run(np.linspace(0, 50, 100), np.sin(np.linspace(0, 50, 100) * 0.3) + np.random.randn(100)*0.1)),
    ('ripley_k_run', lambda: api.ripley_k_run(np.random.uniform(0, 10, (30, 2)))),
    ('rose_diagram_run', lambda: api.rose_diagram_run(np.random.uniform(0, 360, 50), n_bins=12)),
    ('impute_missing_run', lambda: api.impute_missing_run([[1.0, 2.0, np.nan], [4.0, np.nan, 6.0], [7.0, 8.0, 9.0]], 'mean')),
    ('transform_run', lambda: api.transform_run(np.abs(np.random.randn(10, 4)) + 1, 'hellinger')),
    ('subset_data_run', lambda: api.subset_data_run(np.random.randn(10, 5), [0, 2, 4], [1, 3])),
    ('missing_summary_run', lambda: api.missing_summary_run([[1.0, 2.0, float('nan')], [4.0, float('nan'), 6.0]])),
]
ok = 0; fail = 0
for name, fn in tests:
    try:
        r = fn()
        if r.get('ok'):
            print(f'  [OK]   {name}')
            ok += 1
        else:
            err = r.get('error', '?')[:200]
            et = r.get('error_type', '?')
            print(f'  [FAIL] {name}: [{et}] {err}')
            fail += 1
    except Exception as e:
        print(f'  [EXC]  {name}: {type(e).__name__}: {str(e)[:200]}')
        fail += 1
print(f'\n=== Total: {ok} pass, {fail} fail ===')
