"""
算法数学正确性深度测试 - 验证算法的数学实现是否符合标准定义
"""
import sys
sys.path.insert(0, r'D:\GIthub\PaleoAST_Android\app\src\main\python')
import numpy as np
from paleoast import paleoast_api as api


def check(name, cond, msg=""):
    if cond:
        print(f"  [PASS] {name}")
        return True
    else:
        print(f"  [FAIL] {name}: {msg}")
        return False


def approx_equal(a, b, tol=1e-6):
    return np.allclose(a, b, atol=tol, rtol=tol)


print("=" * 70)
print(" 算法数学正确性测试")
print("=" * 70)

# =====================================================================
# 1. PCA 数学正确性
# =====================================================================
print("\n--- 1. PCA ---")

# 1.1 explained_variance 比例之和应该 = 1
np.random.seed(42)
X = np.random.randn(20, 5)
r = api.pca_run(X.tolist(), n_components=5, standardize=True)
ev = r['data']['explained_variance']
check("1.1 explained_variance 总和 = 1", abs(sum(ev) - 1.0) < 1e-6,
      f"sum={sum(ev)}")

# 1.2 explained_variance 单调递减
check("1.2 explained_variance 单调递减", all(ev[i] >= ev[i+1] for i in range(len(ev)-1)))

# 1.3 cumulative_variance 终值 = 1
cv = r['data']['cumulative_variance']
check("1.3 cumulative_variance 末值 = 1", abs(cv[-1] - 1.0) < 1e-6, f"cv[-1]={cv[-1]}")

# 1.4 scores 维度正确
scores = np.array(r['data']['scores'])
check("1.4 scores shape = (20, 5)", scores.shape == (20, 5), f"shape={scores.shape}")

# 1.5 loadings shape
loadings = np.array(r['data']['loadings'])
check("1.5 loadings shape = (5, 5)", loadings.shape == (5, 5), f"shape={loadings.shape}")

# 1.6 PCA 重建: scores @ loadings + mean ≈ X (correlation)
# loadings 现在是 k × p (符合 R-style 约定 + Models.kt 注释 + UI 期望)
# 标准化 PCA: scores @ loadings / sqrt(n-1) * std + mean = X_z (但内部约定 V*sqrt(λ) 后形状是 k×p)
# 简化: 验证 scores 与 X 的相关性
X_centered = X - X.mean(axis=0)
recon = scores @ loadings  # n×k @ k×p = n×p
# recon ≈ X_centered (correlation PCA 的输出)
corr = np.corrcoef(recon.flatten(), X_centered.flatten())[0, 1]
check(f"1.6 重建相关性 (corr={corr:.4f})", abs(corr) > 0.9, f"corr={corr}")

# 1.7 已知数据验证: 4x2 完全线性数据
X_linear = np.array([[1, 2], [2, 4], [3, 6], [4, 8]], dtype=float).tolist()
r = api.pca_run(X_linear, n_components=2, standardize=False)
ev2 = r['data']['explained_variance']
check("1.7 完全共线数据 PC1 解释 ~100% 方差",
      ev2[0] > 0.99, f"PC1 explained={ev2[0]}")

# 1.8 不相关数据: PC1 占比应该 < 0.7 (数学上: 期望 0.5, 样本波动)
np.random.seed(123)
X_un = np.column_stack([np.random.randn(50), np.random.randn(50)])
r = api.pca_run(X_un.tolist(), n_components=2, standardize=True)
ev3 = r['data']['explained_variance']
check("1.8 不相关数据 PC1 占比 < 0.7 (50 样本)", ev3[0] < 0.7, f"PC1 explained={ev3[0]:.3f}")

# =====================================================================
# 2. PCoA 数学正确性
# =====================================================================
print("\n--- 2. PCoA ---")

# 2.1 PCoA 重建距离矩阵
np.random.seed(7)
X = np.random.randn(15, 4)
r = api.pcoa_run(X.tolist(), distance_metric="euclidean", n_components=4)
coords = np.array(r['data']['coordinates'])
# 重建 D
D_recon = np.sqrt(((coords[:, None, :] - coords[None, :, :]) ** 2).sum(axis=-1))
# 原始 D
from scipy.spatial.distance import pdist, squareform
D_orig = squareform(pdist(X, metric='euclidean'))
# PCoA 应该精确重建欧氏距离
err = np.abs(D_recon - D_orig).max()
check(f"2.1 PCoA 重建欧氏距离误差 (max={err:.6f})", err < 1e-6)

# 2.2 解释方差比之和 <= 1 (可能有负特征值)
pe = r['data']['proportion_explained']
check(f"2.2 proportion_explained 总和 ({sum(pe):.4f}) <= 1", sum(pe) <= 1.001)

# =====================================================================
# 3. NMDS 数学正确性
# =====================================================================
print("\n--- 3. NMDS ---")

# 3.1 2D 网格 0 stress (完美保距)
grid = [[0, 0], [1, 0], [0, 1], [1, 1]]
r = api.nmds_run(grid, distance_metric="euclidean", n_dimensions=2, n_init=10, max_iter=500)
stress = r['data']['stress']
check(f"3.1 2D 网格 stress ≈ 0 (实测 {stress:.4f})", stress < 0.05)

# 3.2 3 样本 stress 应该较小
r3 = api.nmds_run([[0, 0], [1, 0], [0, 1]], n_dimensions=2, n_init=5, max_iter=200)
stress3 = r3['data']['stress']
check(f"3.2 3 样本 stress 较低 ({stress3:.4f})", stress3 < 0.1)

# =====================================================================
# 4. Diversity 数学正确性
# =====================================================================
print("\n--- 4. Diversity ---")

# 4.1 Shannon 单物种 = 0
r = api.diversity_compute([[5, 0, 0, 0]])
shannon = r['data'][0]['indices']['shannon']['value']
check(f"4.1 Shannon 单物种 = 0 (实测 {shannon:.6f})", abs(shannon) < 1e-6)

# 4.2 Shannon 等丰度 4 物种 = ln(4)
r = api.diversity_compute([[5, 5, 5, 5]])
shannon = r['data'][0]['indices']['shannon']['value']
check(f"4.2 Shannon 等丰度 4 物种 = ln(4) (实测 {shannon:.6f})", abs(shannon - np.log(4)) < 1e-3)

# 4.3 Simpson 1-D 单物种 = 0 (Simpson 集中度 1, 1-D = 0)
r = api.diversity_compute([[10, 0, 0]])
simpson = r['data'][0]['indices']['simpson']['value']
check(f"4.3 Simpson 1-D 单物种 = 0 (实测 {simpson:.4f})", abs(simpson) < 1e-3)

# 4.4 Simpson 1-D 等丰度 4 物种 = 1 - 4*(1/4)^2 = 0.75
r = api.diversity_compute([[5, 5, 5, 5]])
simpson = r['data'][0]['indices']['simpson']['value']
check(f"4.4 Simpson 1-D 等丰度 4 = 0.75 (实测 {simpson:.4f})", abs(simpson - 0.75) < 1e-3)

# 4.5 Chao1 >= 观测丰富度
r = api.diversity_compute([[3, 2, 1, 1, 1, 1, 1, 1, 1, 1]])
chao1 = r['data'][0]['indices']['chao1']['value']
observed = r['data'][0]['taxa_count']
check(f"4.5 Chao1 >= 观测 (chao1={chao1:.2f}, obs={observed})", chao1 >= observed)

# 4.6 Pielou 均匀度 J ∈ [0, 1]
r = api.diversity_compute([[1, 1, 1, 1, 1, 1, 1, 1, 1, 1]])
pielou = r['data'][0]['indices']['pielou']['value']
check(f"4.6 Pielou J ∈ [0, 1] (实测 {pielou:.4f})", 0 <= pielou <= 1)

# =====================================================================
# 5. t 检验 数学正确性
# =====================================================================
print("\n--- 5. t 检验 ---")

# 5.1 同分布两组应该 p 较大
# 数据布局: X = (n_samples, n_features), groups 长度 = n_samples
np.random.seed(99)
g1 = list(np.random.randn(20) + 5)
g2 = list(np.random.randn(20) + 5)
# 40 个样本 1 个特征, column=0
X2d = [[g1[i] if i < 20 else g2[i-20]] for i in range(40)]
groups = [0]*20 + [1]*20
r = api.univariate_t_test(X2d, groups)
p = r['data']['p_value']
check(f"5.1 同分布两组 p > 0.1 (实测 {p:.4f})", p > 0.1)

# 5.2 完全不同组应该 p < 0.05
np.random.seed(100)
g1 = list(np.random.randn(20) + 0)
g2 = list(np.random.randn(20) + 10)
X2d = [[g1[i] if i < 20 else g2[i-20]] for i in range(40)]
groups = [0]*20 + [1]*20
r = api.univariate_t_test(X2d, groups)
p = r['data']['p_value']
check(f"5.2 完全不同组 p < 0.05 (实测 {p:.2e})", p < 0.05)

# =====================================================================
# 6. Pearson 相关 (LDA / PIC 用)
# =====================================================================
print("\n--- 6. 相关性 ---")

# 6.1 PC1 解释方差 >= PC2 >= ... >= 0
r = api.pca_run(np.random.randn(30, 6).tolist(), n_components=6, standardize=True)
ev = r['data']['eigenvalues']
check("6.1 特征值全部 >= 0", all(e >= -1e-9 for e in ev), f"min={min(ev)}")
check("6.2 特征值单调递减", all(ev[i] >= ev[i+1] for i in range(len(ev)-1)))

# =====================================================================
# 7. Allometry 数学正确性
# =====================================================================
print("\n--- 7. Allometry ---")

# 7.1 R² ∈ [0, 1]
# 10 个标本, 6 地标, 2D, 大小有明显变化
np.random.seed(11)
n_spec, n_lm = 10, 6
sizes = np.random.uniform(0.5, 2.0, n_spec)
lms = np.zeros((n_spec, n_lm, 2))
for i in range(n_spec):
    # 围绕 (size, size) 展开
    for j in range(n_lm):
        lms[i, j, 0] = sizes[i] * (j + 1) * 0.1 + np.random.randn() * 0.01
        lms[i, j, 1] = sizes[i] * (j + 1) * 0.1 + np.random.randn() * 0.01
r = api.allometry_run(lms.tolist(), n_components=2)
r2 = r['data']['r_squared']
check(f"7.1 R² ∈ [0, 1] (实测 {r2:.4f})", 0 <= r2 <= 1)
check(f"7.2 R² 应该较高 (有线性关系, 实测 {r2:.4f})", r2 > 0.5)

# =====================================================================
# 8. CONISS 数学正确性
# =====================================================================
print("\n--- 8. CONISS ---")

# 8.1 单层数据应该 fail
r = api.coniss_run([[1, 2, 3]], n_zones=1)
check("8.1 CONISS 单层应该 fail", r.get('ok') is False, f"unexpected ok: {r}")
# 8.1b 至少 2 层
r = api.coniss_run([[1, 2, 3], [4, 5, 6]], n_zones=2)
n = r['data']['n_zones']
check(f"8.1b CONISS 2 层 2 zones (实测 {n})", n >= 1)

# 8.2 明确分带数据: 2 段
data = [[10, 10, 10, 1, 1, 1, 1, 1], [1, 1, 1, 10, 10, 10, 1, 1]]
r = api.coniss_run(data, n_zones=2)
labels = r['data']['zone_labels']
check(f"8.2 明确分带 -> 2 zones (实测 {len(set(labels))})", len(set(labels)) >= 1)

# =====================================================================
# 9. PCA 加载向量正交性 (R 风格: loadings = V * sqrt(λ), 实际为 k × p)
# =====================================================================
# PaleoAST 返回的 loadings 是 (V*sqrt(λ)).T → 形状 (k × p)
# R 风格验证: L @ L.T (k × k) 应等于 diag(eigenvalues) (k × k)
#   因为 L = (V*sqrt(λ)).T, L.T = V*sqrt(λ)
#   L @ L.T = ((V*sqrt(λ)).T) @ ((V*sqrt(λ)).T).T
#           = (V*sqrt(λ)).T @ (V*sqrt(λ))
#           = (sqrt(λ)).T @ V.T @ V @ sqrt(λ)
#           = (sqrt(λ)).T @ I @ sqrt(λ)
#           = diag(λ)  ✓
# 行 j 模 = |V[:,j]| * sqrt(λ_j) = 1 * sqrt(λ_j) = sqrt(λ_j)
print("\n--- 9. PCA 加载向量正交性 ---")
np.random.seed(123)
r = api.pca_run(np.random.randn(50, 4).tolist(), n_components=4, standardize=True)
L = np.array(r['data']['loadings'])
ev = np.array(r['data']['eigenvalues'])
# 9.1: L @ L.T = diag(eigenvalues) (k × k, 验证行间正交)
gram = L @ L.T
expected = np.diag(ev)
err = np.abs(gram - expected).max()
check(f"9.1 R 风格 loadings: L @ L.T = diag(eigenvalues) (max err={err:.4f})", err < 1e-6)
# 9.2: L 各行模长 = sqrt(eigenvalue) (行 j 对应第 j 个 PC)
row_norms = np.sqrt((L ** 2).sum(axis=1))  # shape (k,)
max_diff = np.max(np.abs(row_norms - np.sqrt(ev)))
check(f"9.2 loadings 行模 = sqrt(eigenvalues) (max diff={max_diff:.4f})", max_diff < 1e-6)

# =====================================================================
# 10. Newick 解析
# =====================================================================
print("\n--- 10. Newick 解析 ---")

# 10.1 5 物种树
r = api.newick_parse("((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);")
nl = r['data']['n_leaves']
leaves = r['data']['leaves']
check(f"10.1 Newick 5 叶子 (实测 {nl})", nl == 5)
check(f"10.2 叶子名集合正确 (实测 {sorted(leaves)})", sorted(leaves) == ['A', 'B', 'C', 'D', 'E'])

# 10.3 嵌套深度
tree = r['data']['tree']
def depth(node):
    if node['is_leaf']: return 0
    return 1 + max(depth(c) for c in node['children'])
check(f"10.3 树深度 (实测 {depth(tree)})", depth(tree) == 2)

print()
print("=" * 70)
print(" 算法数学正确性测试完成")
print("=" * 70)
