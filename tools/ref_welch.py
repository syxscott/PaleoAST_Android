"""Independent reference values for the Welch t-test regression test.

Run with: conda run -n dev python tools/ref_welch.py
"""

from scipy import stats
import numpy as np

x = np.array([10.0, 11.0, 9.0, 10.5, 9.5])
y = np.array([12.0, 13.5, 11.0, 12.5, 12.8])
r = stats.ttest_ind(x, y, equal_var=False)
print(f"t={r.statistic:.10f} df={r.df:.10f} p={r.pvalue:.10e}")
print(f"normal-approx p={2 * stats.norm.sf(abs(r.statistic)):.10e}")

# Anderson-Darling-free check for the normality guard: constant series
const = [7.5] * 10
print("constant series variance:", np.var(const, ddof=1))
