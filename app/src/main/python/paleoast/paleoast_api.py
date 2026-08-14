"""
PaleoAST Android API 门面
==========================

封装 PaleoAST 算法层为 Kotlin 可调用的纯函数.

设计原则:
  1. 所有函数都是 top-level pure function, 不依赖 Qt / matplotlib
  2. 输入输出全部用 Python 原生类型 (list, dict, str, float, int, bool, None)
     numpy 数组在边界处 .tolist() / np.array(list) 转换
  3. 不抛异常穿透到 Kotlin — 错误用返回 dict {"ok": False, "error": "..."}
  4. 函数命名约定: snake_case, 模块前缀 (pca_*, diversity_*)

Kotlin 端调用示例:
    val py = Python.getInstance()
    val api = py.getModule("paleoast.paleoast_api")
    val result = api.callAttr("pca_run", matrix_2d_list, 2).toJava(Map::class.java)
"""

from __future__ import annotations

import logging
import time
import traceback
from typing import Any

import numpy as np

logger = logging.getLogger(__name__)


# =============================================================================
# 工具函数: 把 dataclass / numpy 结果转 Kotlin 友好的 dict
# =============================================================================


def _to_dict(obj: Any) -> Any:
    """递归把 dataclass / numpy 转原生 dict / list"""
    if obj is None or isinstance(obj, (str, int, float, bool)):
        return obj
    if isinstance(obj, np.ndarray):
        return obj.tolist()
    if isinstance(obj, (list, tuple)):
        return [_to_dict(x) for x in obj]
    if isinstance(obj, dict):
        return {str(k): _to_dict(v) for k, v in obj.items()}
    if hasattr(obj, "__dataclass_fields__"):
        return {k: _to_dict(getattr(obj, k)) for k in obj.__dataclass_fields__}
    if isinstance(obj, (np.floating,)):
        return float(obj)
    if isinstance(obj, (np.integer,)):
        return int(obj)
    if isinstance(obj, np.bool_):
        return bool(obj)
    return str(obj)


def _ok(payload: Any) -> dict:
    return {"ok": True, "data": _to_dict(payload)}


def _err(e: Exception) -> dict:
    logger.exception("API error: %s", e)
    return {
        "ok": False,
        "error": str(e),
        "error_type": type(e).__name__,
        "traceback": traceback.format_exc(limit=3),
    }


def _to_matrix(values: Any) -> np.ndarray:
    """把 Kotlin/Java 传来的 List<List<Number>> 转 numpy 数组"""
    return np.asarray(values, dtype=np.float64)


def _validate_2d(X: np.ndarray, name: str = "data", min_rows: int = 1, min_cols: int = 1) -> None:
    """统一的 2D 矩阵校验 — 抛出 ValueError 让 _err 捕获"""
    if X.ndim != 2:
        raise ValueError(f"{name} must be 2D, got {X.ndim}D shape={X.shape}")
    if X.shape[0] < min_rows:
        raise ValueError(f"{name} needs at least {min_rows} rows, got {X.shape[0]}")
    if X.shape[1] < min_cols:
        raise ValueError(f"{name} needs at least {min_cols} cols, got {X.shape[1]}")


def _validate_groups(groups: list, n_rows: int, name: str = "groups") -> None:
    """校验分组标签长度匹配矩阵行数"""
    if len(groups) != n_rows:
        raise ValueError(
            f"{name} length ({len(groups)}) must match data rows ({n_rows})"
        )


# =============================================================================
# 元信息
# =============================================================================


def get_version() -> str:
    """返回 PaleoAST Android 内核版本"""
    return "0.1.0"


def get_kernel_info() -> dict:
    """返回 Python / numpy / scipy / sklearn 版本信息 (用于诊断)"""
    import sys
    import numpy
    import scipy
    try:
        import sklearn
        sklearn_v = sklearn.__version__
    except ImportError:
        sklearn_v = None
    return {
        "paleoast_version": get_version(),
        "python_version": ".".join(map(str, sys.version_info[:3])),
        "numpy_version": numpy.__version__,
        "scipy_version": scipy.__version__,
        "sklearn_version": sklearn_v,
        "platform": "Android (Chaquopy)",
    }


def ping() -> dict:
    """健康检查, 返回 {"pong": True, "ts": <unix_ms>}"""
    return {"pong": True, "ts": int(time.time() * 1000)}


# =============================================================================
# 多元统计
# =============================================================================


def pca_run(values: Any, n_components: int = 2, standardize: bool = True) -> dict:
    """
    主成分分析 (PCA)

    Args:
        values: 2D 数组 [[x_00, x_01, ...], [x_10, x_11, ...], ...]
        n_components: 保留的主成分数
        standardize: 是否先做 z-score 标准化

    Returns:
        {"ok": True, "data": {
            "scores":              [...],   # n_samples × n_components
            "loadings":            [...],   # n_components × n_features
            "eigenvalues":         [...],
            "explained_variance":  [...],
            "cumulative_variance": [...],
            "mean_vector":         [...],
            "std_vector":          [...],  (仅 standardize=True)
            "n_components":        int,
            "method":              str,
        }}
    """
    try:
        from paleoast.statistics.pca import PCAAnalyzer
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=2, min_cols=2)
        if n_components > min(X.shape):
            raise ValueError(f"n_components ({n_components}) exceeds min(n, p) = {min(X.shape)}")
        analyzer = PCAAnalyzer()
        method = "correlation" if standardize else "covariance"
        result = analyzer.analyze(X, n_components=n_components, method=method)
        # 内部 explained_variance / cumulative_variance 是 0-100 百分比, 归一化到 0-1
        ev_pct = np.asarray(result.explained_variance, dtype=np.float64)
        cv_pct = np.asarray(result.cumulative_variance, dtype=np.float64)
        mean_vec = getattr(result, "mean_vector", None)
        std_vec = getattr(result, "std_vector", None)
        if mean_vec is None: mean_vec = []
        if std_vec is None: std_vec = []
        return _ok({
            "scores":              np.asarray(result.scores).tolist(),
            "loadings":            np.asarray(result.loadings).tolist(),
            "eigenvalues":         np.asarray(result.eigenvalues).tolist(),
            "explained_variance":  (ev_pct / 100.0).tolist(),
            "cumulative_variance": (cv_pct / 100.0).tolist(),
            "mean_vector":         list(mean_vec),
            "std_vector":          list(std_vec),
            "n_components":        int(result.n_components),
            "method":              str(result.method),
        })
    except Exception as e:
        return _err(e)


def pcoa_run(
    values: Any,
    distance_metric: str = "bray",
    n_components: int = 2,
) -> dict:
    """
    主坐标分析 (PCoA) — 接受原始数据矩阵, 先算距离再 PCoA
    """
    try:
        from paleoast.statistics.pcoa import PCoAAnalyzer
        from paleoast.statistics.distance_metrics import compute_distance_matrix
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=2, min_cols=1)
        metric_norm = "bray_curtis" if distance_metric.lower() == "bray" else distance_metric
        dm = compute_distance_matrix(X, metric=metric_norm)
        analyzer = PCoAAnalyzer()
        result = analyzer.analyze(dm.matrix, n_components=n_components, metric=metric_norm)
        # 内部 proportion_explained 是 0-100 百分比, 归一化到 0-1 (UI 直接 *100 显示)
        pe = result.proportion_explained
        if pe is not None:
            pe = pe / 100.0 if hasattr(pe, "__div__") else [v / 100.0 for v in pe]
        ev = result.eigenvalues
        if ev is not None:
            ev = ev / 100.0 if hasattr(ev, "__div__") else [v / 100.0 for v in ev]
        return _ok({
            "coordinates":            _to_matrix(result.coordinates).tolist(),
            "eigenvalues":             ev.tolist() if hasattr(ev, "tolist") else list(ev),
            "proportion_explained":   pe.tolist() if hasattr(pe, "tolist") else list(pe),
            "n_components":           int(n_components),
            "distance_metric":         metric_norm,
            "distance_matrix":         dm.matrix.tolist() if hasattr(dm.matrix, "tolist") else list(dm.matrix),
            "row_labels":              list(dm.row_labels) if hasattr(dm, "row_labels") and dm.row_labels else [],
        })
    except Exception as e:
        return _err(e)


def nmds_run(
    values: Any,
    distance_metric: str = "bray",
    n_dimensions: int = 2,
    n_init: int = 10,
    max_iter: int = 500,
    seed: int = 42,
    stress_formula: str = "raw_stress",
) -> dict:
    """
    非度量多维标度 (NMDS)

    Args:
        values: 2D 矩阵
        distance_metric: 距离度量
        n_dimensions: 目标维度
        n_init: 随机重启数
        max_iter: 最大迭代
        seed: 随机种子
        stress_formula: 'raw_stress' (默认, 与 desktop v1.0.0 对齐)
                        或 'stress_1' (Kruskal 1964 canonical, R vegan::monoMDS)
    """
    try:
        from paleoast.statistics.nmds import NMDSAnalyzer
        from paleoast.statistics.distance_metrics import compute_distance_matrix
        X = _to_matrix(values)
        metric_norm = "bray_curtis" if distance_metric.lower() == "bray" else distance_metric
        dm = compute_distance_matrix(X, metric=metric_norm)
        analyzer = NMDSAnalyzer()
        result = analyzer.analyze(
            distance_matrix=dm.matrix,
            n_dimensions=n_dimensions,
            metric=metric_norm,
            max_iterations=max_iter,
            n_restarts=n_init,
            random_seed=seed,
            method=stress_formula,
        )
        return _ok(result)
    except Exception as e:
        return _err(e)


# =============================================================================
# 生态
# =============================================================================


def diversity_compute(values: Any) -> dict:
    """
    多样性指数计算

    Args:
        values: 1D list 或 2D (samples × species) 丰度矩阵
                若 1D: 视为一个群落
                若 2D: 逐行计算, 返回 list[dict]

    Returns:
        {"ok": True, "data": [
            {"shannon", "simpson", "chao1", "observed", "fisher"}, ...
        ]}
    """
    try:
        from paleoast.ecology.diversity import compute_diversity_indices
        arr = np.asarray(values, dtype=np.float64)
        if arr.ndim == 1:
            arr = arr.reshape(1, -1)
        results = [compute_diversity_indices(row) for row in arr]
        return _ok(results)
    except Exception as e:
        return _err(e)


def rarefaction_compute(values: Any, n_steps: int = 20, method: str = "individual") -> dict:
    """
    稀疏化曲线 (Rarefaction)

    Returns:
        {"ok": True, "data": {
            "sample_sizes":   [...],
            "expected_richness": [...],
        }}
    """
    try:
        from paleoast.ecology.rarefaction import compute_rarefaction
        arr = np.asarray(values, dtype=np.float64)
        if arr.ndim > 1:
            arr = arr.sum(axis=0)
        result = compute_rarefaction(arr, n_points=n_steps)
        # RarefactionResult 字段: expected_taxa / sample_sizes (在 N 范围内的 n 数组)
        return _ok({
            "sample_sizes":       list(range(1, len(result.expected_taxa) + 1)),
            "expected_richness":  result.expected_taxa.tolist() if hasattr(result.expected_taxa, "tolist") else list(result.expected_taxa),
        })
    except Exception as e:
        return _err(e)


def spectral_demo() -> dict:
    """
    演示用 Lomb-Scargle 频谱: 合成一个含 4.0 周期信号 + 噪声的时序, 返回频谱
    """
    try:
        import numpy as np
        np.random.seed(42)
        t = np.linspace(0, 50, 200)  # 200 个时间点, 跨度 50
        # 真实信号: 周期 4 + 周期 11 + 噪声
        signal = (2.0 * np.sin(2 * np.pi * t / 4.0)
                  + 1.2 * np.sin(2 * np.pi * t / 11.0)
                  + 0.5 * np.random.randn(len(t)))
        # 模拟化石丰度 (非负整数)
        abundances = np.maximum(0, np.round(signal * 5 + 10)).astype(int).astype(float)
        # 简化: 用 numpy FFT 求功率谱
        from numpy.fft import rfft, rfftfreq
        n = len(abundances)
        freqs_full = rfftfreq(n, d=(t[1] - t[0]))
        psd = np.abs(rfft(abundances - abundances.mean())) ** 2
        # 截到前 30 个频率
        n_show = min(50, len(freqs_full))
        freqs = freqs_full[1:n_show].tolist()  # 去掉 DC
        power = psd[1:n_show].tolist()
        # 找主峰
        peak_idx = int(np.argmax(power))
        peak_period = 1.0 / freqs[peak_idx] if freqs[peak_idx] > 0 else 0.0
        return _ok({
            "frequencies": freqs,
            "power": power,
            "peak_period": peak_period,
            "peak_index": peak_idx,
            "n_points": n,
            "time_span": float(t[-1] - t[0]),
        })
    except Exception as e:
        return _err(e)


def fbd_demo(
    time_span: float = 30.0,
    birth_rate: float = 0.8,
    death_rate: float = 0.4,
    sampling_rate: float = 0.1,
    seed: int = 42,
) -> dict:
    """
    演示用 FBD 模拟: 简单的 birth-death 过程 + 化石采样

    Args:
        time_span:   总时长 (Ma)
        birth_rate:  λ - 分化率
        death_rate:  μ - 灭绝率
        sampling_rate: ψ - 化石采样率
        seed:        随机种子
    """
    try:
        import numpy as np
        np.random.seed(seed)
        n_steps = 100
        dt = time_span / n_steps
        times = np.linspace(0, time_span, n_steps + 1)
        # 单个 lineage 的简化模拟
        diversities = []
        occurrences = []
        # 起始谱系
        n_lineages = 1
        for i, t in enumerate(times):
            # birth-death
            births = np.random.binomial(max(0, n_lineages), birth_rate * dt)
            deaths = np.random.binomial(max(0, n_lineages), death_rate * dt)
            n_lineages = max(0, n_lineages + births - deaths)
            diversities.append(n_lineages)
            # 化石采样
            occ = np.random.binomial(n_lineages, sampling_rate * dt * 10)
            occurrences.append(int(occ))
        diversities = [int(d) for d in diversities]
        return _ok({
            "times": times.tolist(),
            "diversities": diversities,
            "occurrences": occurrences,
            "peak_diversity": float(max(diversities)),
            "final_diversity": float(diversities[-1]),
            "parameters": {
                "time_span": time_span,
                "birth_rate": birth_rate,
                "death_rate": death_rate,
                "sampling_rate": sampling_rate,
            }
        })
    except Exception as e:
        return _err(e)


# =============================================================================
# 导出 (Phase 4)
# =============================================================================


def export_csv(
    values: Any,
    col_labels: Any = None,
    row_labels: Any = None,
    output_path: str = "",
) -> dict:
    """
    导出数据为 CSV

    Args:
        values:      2D 数组
        col_labels:  list[str]  (列名)
        row_labels:  list[str]  (行名, 可选)
        output_path: 输出文件路径 (Android 上为 /data/data/.../files/...csv)
    """
    try:
        import csv as _csv
        X = _to_matrix(values)
        n_rows, n_cols = X.shape
        with open(output_path, "w", encoding="utf-8", newline="") as f:
            w = _csv.writer(f)
            # 头部
            header = [""]
            if col_labels and len(col_labels) == n_cols:
                header.extend(list(col_labels))
            else:
                header.extend([f"col_{i}" for i in range(n_cols)])
            w.writerow(header)
            # 数据
            for i in range(n_rows):
                row = []
                if row_labels and i < len(row_labels):
                    row.append(row_labels[i])
                else:
                    row.append(f"row_{i}")
                for j in range(n_cols):
                    v = X[i, j]
                    if np.isnan(v):
                        row.append("")
                    else:
                        row.append(f"{v:.6f}")
                w.writerow(row)
        return _ok({"path": output_path, "n_rows": n_rows, "n_cols": n_cols})
    except Exception as e:
        return _err(e)


def export_pca_png(scores: Any, output_path: str = "", title: str = "PCA") -> dict:
    """
    把 PCA scores 导出为 PNG。Android 上优先用 matplotlib (依赖可选);
    若 matplotlib 不可用, fallback 到纯文本 summary (CSV + 头信息) 写到 output_path
    (把 .png 替换为 .txt)。
    """
    try:
        import numpy as np
        S = _to_matrix(scores)
        if S.shape[1] < 2:
            raise ValueError("scores must have at least 2 dimensions")
        try:
            import matplotlib
            matplotlib.use("Agg")
            import matplotlib.pyplot as plt
            fig, ax = plt.subplots(figsize=(8, 6), dpi=120)
            ax.scatter(S[:, 0], S[:, 1], alpha=0.75, edgecolor="white", s=60, c="#0B7B75")
            ax.set_xlabel("PC1")
            ax.set_ylabel("PC2")
            ax.set_title(title)
            ax.axhline(0, color="gray", linewidth=0.5, alpha=0.5)
            ax.axvline(0, color="gray", linewidth=0.5, alpha=0.5)
            ax.grid(True, alpha=0.3)
            fig.tight_layout()
            fig.savefig(output_path, dpi=120, bbox_inches="tight")
            plt.close(fig)
            return _ok({"path": output_path, "n_points": int(S.shape[0]), "renderer": "matplotlib"})
        except ImportError as mat_err:
            # matplotlib 不可用 (Android 默认): fallback 到 CSV 文本
            import os
            base, _ = os.path.splitext(output_path)
            txt_path = base + ".txt"
            with open(txt_path, "w", encoding="utf-8") as f:
                f.write(f"{title}\n")
                f.write(f"n_points={S.shape[0]}, n_dims={S.shape[1]}\n")
                f.write("# PC1\tPC2\n")
                for row in S:
                    f.write(f"{row[0]:.6f}\t{row[1]:.6f}\n")
            return _ok({
                "path":       txt_path,
                "n_points":   int(S.shape[0]),
                "renderer":   "csv_fallback",
                "note":       f"matplotlib 不可用 ({mat_err.name}); 用 CSV 文本代替 PNG",
            })
    except Exception as e:
        return _err(e)


def export_report_html(
    output_path: str = "",
    title: str = "PaleoAST Analysis Report",
    sections: Any = None,
) -> dict:
    """
    导出 HTML 报告 — 简单的 HTML 模板, 内嵌数据 + 结果

    Args:
        output_path: 输出文件路径
        title:       报告标题
        sections:    list of {heading, content (markdown-lite)}
    """
    try:
        if sections is None:
            sections = []
        html_parts = [
            "<!DOCTYPE html>",
            "<html><head><meta charset='utf-8'>",
            f"<title>{title}</title>",
            "<style>",
            "body { font-family: -apple-system, 'Segoe UI', sans-serif; max-width: 900px; margin: 32px auto; padding: 0 16px; color: #222; }",
            "h1 { color: #0B7B75; border-bottom: 2px solid #0B7B75; padding-bottom: 8px; }",
            "h2 { color: #065F5B; margin-top: 32px; }",
            "table { border-collapse: collapse; width: 100%; margin: 12px 0; }",
            "th, td { border: 1px solid #ddd; padding: 8px 12px; text-align: left; }",
            "th { background: #E6F6F5; color: #054A47; }",
            "tr:nth-child(even) { background: #f9f9f9; }",
            "code { background: #f4f4f4; padding: 2px 4px; border-radius: 3px; }",
            ".meta { color: #666; font-size: 12px; margin-top: 8px; }",
            "</style></head><body>",
            f"<h1>{title}</h1>",
            f"<p class='meta'>Generated by PaleoAST Android · {time.strftime('%Y-%m-%d %H:%M:%S')}</p>",
        ]
        def _html_escape(s: str) -> str:
            """HTML 转义防 XSS + 布局破坏 (v0.7.0+)"""
            return (str(s)
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace('"', "&quot;")
                    .replace("'", "&#39;"))
        for sec in sections:
            heading = sec.get("heading", "") if isinstance(sec, dict) else ""
            content = sec.get("content", "") if isinstance(sec, dict) else str(sec)
            html_parts.append(f"<h2>{_html_escape(heading)}</h2>")
            # 简单 markdown: 换行 -> <br>, `code` -> <code>
            content_html = _html_escape(content).replace("\n", "<br>")
            html_parts.append(f"<div>{content_html}</div>")
        html_parts.append("</body></html>")
        with open(output_path, "w", encoding="utf-8") as f:
            f.write("\n".join(html_parts))
        return _ok({"path": output_path, "size": sum(len(p) for p in html_parts)})
    except Exception as e:
        return _err(e)


# =============================================================================
# 形态测量
# =============================================================================


def gpa_run_2d(landmarks: Any) -> dict:
    """
    2D 普氏分析 (Generalized Procrustes Analysis)

    Args:
        landmarks: 3D 数组 [n_specimens, n_landmarks, 2]
    """
    try:
        from paleoast.morphometrics.gpa import GPAAnalyzer
        import numpy as np
        X = _to_matrix(landmarks)
        if X.ndim != 3 or X.shape[-1] != 2:
            raise ValueError(f"expected [n, k, 2], got {X.shape}")
        analyzer = GPAAnalyzer()
        result = analyzer.analyze(X)
        return _ok({
            "n_specimens":   int(X.shape[0]),
            "n_landmarks":   int(X.shape[1]),
            "n_iterations":  int(getattr(result, "n_iterations", 0)),
            "converged":     bool(getattr(result, "converged", False)),
            "final_sse":     float(getattr(result, "final_sse", 0.0)),
            "aligned":       np.asarray(result.aligned_configurations).tolist(),
            "mean_shape":    np.asarray(result.consensus).tolist(),
            "centroid_sizes": np.asarray(result.centroid_sizes).tolist(),
            "scales":         np.asarray(result.scales).tolist(),
            "procrustes_distances": np.asarray(result.procrustes_distances).tolist(),
        })
    except Exception as e:
        return _err(e)


def tps_run_2d(
    source_landmarks: Any,
    target_landmarks: Any,
    grid_shape: int = 20,
) -> dict:
    """
    2D Thin-Plate Spline 变形 (Bookstein 1989)
    把 source 形变到 target, 计算弯曲能量 + 变形网格

    Args:
        source_landmarks: (n_landmarks, 2) source 配置
        target_landmarks: (n_landmarks, 2) target 配置
        grid_shape: 变形网格的分辨率 (NxN)
    """
    try:
        from paleoast.morphometrics.tps import TPSAnalyzer
        import numpy as np
        src = _to_matrix(source_landmarks)
        tgt = _to_matrix(target_landmarks)
        if src.ndim != 2 or tgt.ndim != 2 or src.shape[1] != 2 or tgt.shape[1] != 2:
            raise ValueError(f"expected (n, 2) source/target, got {src.shape} / {tgt.shape}")
        if src.shape[0] != tgt.shape[0]:
            raise ValueError(f"source/target landmark count mismatch: {src.shape[0]} vs {tgt.shape[0]}")
        analyzer = TPSAnalyzer()
        result = analyzer.analyze(src, tgt)
        # 算变形网格
        grid = analyzer.warp_grid(result, grid_shape=(grid_shape, grid_shape)) if hasattr(analyzer, "warp_grid") else None
        return _ok({
            "n_landmarks":   int(src.shape[0]),
            "bending_energy": float(result.bending_energy),
            "source":         np.asarray(result.source, dtype=np.float64).tolist(),
            "target":         np.asarray(result.target, dtype=np.float64).tolist(),
            "grid":           np.asarray(grid, dtype=np.float64).tolist() if grid is not None else [],
            "grid_shape":     list(result.grid_shape) if result.grid_shape else [grid_shape, grid_shape],
        })
    except Exception as e:
        return _err(e)


def gpa_run_3d(landmarks: Any) -> dict:
    """
    3D 普氏分析

    Args:
        landmarks: 3D 数组 [n_specimens, n_landmarks, 3]
    """
    try:
        from paleoast.morpho3d.gpa3d import GPA3D
        import numpy as np
        X = _to_matrix(landmarks)
        if X.ndim != 3 or X.shape[-1] != 3:
            raise ValueError(f"expected [n, k, 3], got {X.shape}")
        configs = [X[i] for i in range(X.shape[0])]
        analyzer = GPA3D()
        result = analyzer.analyze(configs)
        return _ok({
            "n_specimens":   int(X.shape[0]),
            "n_landmarks":   int(X.shape[1]),
            "n_iterations":  int(getattr(result, "n_iterations", 0)),
            "final_spread":  float(getattr(result, "final_spread", 0.0)),
            "aligned":       [c.tolist() for c in result.aligned_configs],
            "mean_shape":    np.asarray(result.mean_config).tolist(),
            "centroid_sizes": np.asarray(result.centroid_sizes).tolist(),
        })
    except Exception as e:
        return _err(e)


# =============================================================================
# 系统发育
# =============================================================================


def distance_upgma(distance_matrix: Any, labels: Any) -> dict:
    """
    UPGMA 距离法建树

    Args:
        distance_matrix: 2D 数组 (n_taxa × n_taxa)
        labels: 1D list[str] 长度 n_taxa

    Returns:
        {"ok": True, "data": {"newick": str, "tree": {...树形结构...}}}
    """
    try:
        from paleoast.phylogenetics.distance_methods import (
            UPGMA, DistanceMatrix, build_upgma_tree
        )
        dm = _to_matrix(distance_matrix)
        labels = list(labels)
        # 构造 DistanceMatrix
        nested = {labels[i]: {labels[j]: float(dm[i, j]) for j in range(len(labels))}
                  for i in range(len(labels))}
        dmat = DistanceMatrix.from_dict(nested)
        upgma = UPGMA()
        tree = upgma.build(dmat)
        # Newick 字符串
        newick_str = ""
        if hasattr(tree, "to_newick"):
            newick_str = str(tree.to_newick())
        elif hasattr(tree, "to_string"):
            newick_str = str(tree.to_string(format="newick"))
        else:
            newick_str = str(tree)
        return _ok({
            "newick": newick_str,
            "tree": _phylo_to_dict(tree) if tree is not None else None,
        })
    except Exception as e:
        return _err(e)


def _phylo_to_dict(tree) -> dict:
    """
    把 PhyloTree / NewickNode 递归转成 dict (供 Android 渲染)
    """
    try:
        from Bio import Phylo
        from Bio.Phylo.BaseTree import Tree, Clade
    except ImportError:
        Clade = None

    def rec(node, depth=0) -> dict:
        # Bio.Phylo.Clade
        if hasattr(node, "name"):
            name = str(node.name) if node.name else ""
        else:
            name = ""
        if hasattr(node, "branch_length") and node.branch_length is not None:
            length = float(node.branch_length)
        else:
            length = 0.0
        children = []
        if hasattr(node, "clades"):
            for c in node.clades:
                children.append(rec(c, depth + 1))
        return {
            "name": name,
            "length": length,
            "is_leaf": len(children) == 0,
            "children": children,
        }
    root = getattr(tree, "root", tree)
    return rec(root)


# =============================================================================
# 多元统计扩展
# =============================================================================


def _to_distance_matrix(values: Any, metric: str = "bray_curtis") -> Any:
    """values -> scipy DistanceMatrix"""
    from paleoast.statistics.distance_metrics import compute_distance_matrix
    X = _to_matrix(values)
    dm = compute_distance_matrix(X, metric=metric)
    return dm.matrix  # ndarray


def anosim_run(
    values: Any,
    groups: Any,
    distance_metric: str = "bray_curtis",
    n_permutations: int = 999,
) -> dict:
    """
    ANOSIM 分析 (Analysis of Similarities)
    """
    try:
        from paleoast.statistics.anosim import ANOSIMAnalyzer
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=2, min_cols=1)
        D = _to_distance_matrix(values, distance_metric)
        groups_list = [int(g) for g in groups]
        _validate_groups(groups_list, X.shape[0], "groups")
        unique_groups = set(groups_list)
        if len(unique_groups) < 2:
            raise ValueError(f"need at least 2 distinct groups, got {len(unique_groups)}")
        analyzer = ANOSIMAnalyzer()
        result = analyzer.analyze(
            distance_matrix=D,
            groups=groups_list,
            n_permutations=n_permutations,
        )
        return _ok(result)
    except Exception as e:
        return _err(e)


def permanova_run(
    values: Any,
    groups: Any,
    distance_metric: str = "bray_curtis",
    n_permutations: int = 999,
) -> dict:
    """
    PERMANOVA (Permutational Multivariate Analysis of Variance)
    """
    try:
        from paleoast.statistics.permanova import PERMANOVAAnalyzer
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=2, min_cols=1)
        D = _to_distance_matrix(values, distance_metric)
        groups_list = [int(g) for g in groups]
        _validate_groups(groups_list, X.shape[0], "groups")
        unique_groups = set(groups_list)
        if len(unique_groups) < 2:
            raise ValueError(f"need at least 2 distinct groups, got {len(unique_groups)}")
        analyzer = PERMANOVAAnalyzer()
        result = analyzer.analyze(
            distance_matrix=D,
            groups=groups_list,
            n_permutations=n_permutations,
        )
        return _ok(result)
    except Exception as e:
        return _err(e)


def cca_run(
    values: Any,
    environmental: Any,
    n_components: int = 2,
) -> dict:
    """
    CCA 典范对应分析 (Canonical Correspondence Analysis)

    Args:
        values:       物种丰度矩阵 (n_samples × n_species), 即 Y (响应)
        environmental: 环境变量矩阵 (n_samples × n_env), 即 X (解释)
    """
    try:
        from paleoast.statistics.cca import CCAAnalyzer
        Y = _to_matrix(values)       # 物种 (响应)
        X = _to_matrix(environmental)  # 环境 (解释)
        _validate_2d(Y, "values (species)", min_rows=2, min_cols=1)
        _validate_2d(X, "environmental", min_rows=2, min_cols=1)
        if Y.shape[0] != X.shape[0]:
            raise ValueError(f"samples mismatch: species={Y.shape[0]}, env={X.shape[0]}")
        if n_components > min(Y.shape[0] - 1, X.shape[1]):
            raise ValueError(f"n_components ({n_components}) exceeds min(n-1, env_vars) = {min(Y.shape[0]-1, X.shape[1])}")
        analyzer = CCAAnalyzer()
        result = analyzer.analyze(Y, X, n_components=n_components)
        return _ok(result)
    except Exception as e:
        return _err(e)


def lda_run(
    values: Any,
    groups: Any,
    n_components: int = 2,
) -> dict:
    """
    LDA 线性判别分析 (Fisher 1936)

    带严格输入校验:
    - 至少 2 个样本
    - 至少 1 个特征列
    - groups 长度 = n_rows
    - 至少 2 个不同的 group
    - n_components 不超过 (group 数量 - 1)
    """
    try:
        from paleoast.statistics.lda import LDAAnalyzer
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=2, min_cols=1)
        groups_list = [int(g) for g in groups]
        _validate_groups(groups_list, X.shape[0], "groups")
        unique_groups = set(groups_list)
        if len(unique_groups) < 2:
            raise ValueError(f"need at least 2 distinct groups, got {len(unique_groups)}")
        max_components = len(unique_groups) - 1
        if n_components > max_components:
            raise ValueError(f"n_components ({n_components}) exceeds max (groups-1 = {max_components})")
        analyzer = LDAAnalyzer()
        result = analyzer.analyze(X, groups_list, n_components=n_components)
        return _ok(result)
    except Exception as e:
        return _err(e)


def univariate_summary(values: Any, column_names: Any = None) -> dict:
    """
    单变量描述统计
    """
    try:
        from paleoast.statistics.univariate import UnivariateAnalyzer
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=1, min_cols=1)
        analyzer = UnivariateAnalyzer()
        col_names = list(column_names) if column_names else None
        result = analyzer.summary_statistics(X, column_names=col_names)
        return _ok(result)
    except Exception as e:
        return _err(e)


def univariate_t_test(
    values: Any,
    groups: Any,
    column: int = 0,
    paired: bool = False,
) -> dict:
    """
    Student's t 检验 (两组比较)
    """
    try:
        from paleoast.statistics.univariate import UnivariateAnalyzer
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=2, min_cols=1)
        groups_list = [int(g) for g in groups]
        _validate_groups(groups_list, X.shape[0], "groups")
        if column < 0 or column >= X.shape[1]:
            raise ValueError(f"column ({column}) out of range [0, {X.shape[1]})")
        analyzer = UnivariateAnalyzer()
        result = analyzer.t_test(X, column=column, groups=groups_list, paired=paired)
        return _ok(result)
    except Exception as e:
        return _err(e)


def cluster_run(
    values: Any,
    method: str = "ward",
    metric: str = "euclidean",
    n_clusters: int = 2,
) -> dict:
    """
    层次聚类 (Hierarchical Clustering, scipy linkage)

    Args:
        values: 2D 数组 (n_samples × n_variables)
        method: linkage 方法 ('ward', 'complete', 'average', 'single')
        metric: 距离度量 ('euclidean', 'braycurtis', 'jaccard', 'cosine', ...)
        n_clusters: 要划分的簇数 (默认 2)
    """
    try:
        from paleoast.statistics.clustering import ClusteringAnalyzer
        import numpy as np
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=2, min_cols=1)
        if method == "ward" and metric not in ("euclidean",):
            # ward 要求欧氏距离, 自动覆盖
            metric = "euclidean"
        analyzer = ClusteringAnalyzer()
        result = analyzer.analyze(X, method=method, metric=metric, n_clusters=n_clusters)
        return _ok({
            "n_samples":        int(X.shape[0]),
            "method":           str(result.method),
            "metric":           str(result.metric),
            "n_clusters":       int(result.n_clusters),
            "labels":           np.asarray(result.labels, dtype=np.int64).tolist(),
            "cophenetic_corr":  float(result.cophenetic_corr),
            "linkage_matrix":   np.asarray(result.linkage_matrix, dtype=np.float64).tolist(),
            "distance_matrix":  np.asarray(result.distance_matrix, dtype=np.float64).tolist(),
        })
    except Exception as e:
        return _err(e)


def univariate_anova(
    values: Any,
    groups: Any,
    column: int = 0,
) -> dict:
    """
    单因素 ANOVA (多组比较)
    """
    try:
        from paleoast.statistics.univariate import UnivariateAnalyzer
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=2, min_cols=1)
        groups_list = [int(g) for g in groups]
        _validate_groups(groups_list, X.shape[0], "groups")
        if column < 0 or column >= X.shape[1]:
            raise ValueError(f"column ({column}) out of range [0, {X.shape[1]})")
        analyzer = UnivariateAnalyzer()
        result = analyzer.one_way_anova(X, column=column, groups=groups_list)
        return _ok(result)
    except Exception as e:
        return _err(e)


def univariate_kruskal(
    values: Any,
    groups: Any,
    column: int = 0,
) -> dict:
    """
    Kruskal-Wallis H 检验 (非参数多组比较)
    """
    try:
        from paleoast.statistics.univariate import UnivariateAnalyzer
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=2, min_cols=1)
        groups_list = [int(g) for g in groups]
        _validate_groups(groups_list, X.shape[0], "groups")
        if column < 0 or column >= X.shape[1]:
            raise ValueError(f"column ({column}) out of range [0, {X.shape[1]})")
        analyzer = UnivariateAnalyzer()
        result = analyzer.kruskal_wallis(X, column=column, groups=groups_list)
        return _ok(result)
    except Exception as e:
        return _err(e)


def univariate_normality(values: Any, column: int = 0) -> dict:
    """
    正态性检验
    """
    try:
        from paleoast.statistics.univariate import UnivariateAnalyzer
        X = _to_matrix(values)
        _validate_2d(X, "values", min_rows=3, min_cols=1)
        if column < 0 or column >= X.shape[1]:
            raise ValueError(f"column ({column}) out of range [0, {X.shape[1]})")
        analyzer = UnivariateAnalyzer()
        result = analyzer.normality_test(X, column=column)
        return _ok(result)
    except Exception as e:
        return _err(e)


# =============================================================================
# 形态学
# =============================================================================


def allometry_run(
    landmarks_3d: Any,
    n_components: int = 2,
) -> dict:
    """
    异速生长分析 (allometry): 多元回归 shape ~ log(centroid_size)

    Args:
        landmarks_3d: 3D 数组 [n_specimens, n_landmarks, n_dims]
                       通常来自 gpa_run_2d / gpa_run_3d 的 aligned_configurations
        n_components: 用于回归的 PCA 维度数 (None = 全部)
    """
    try:
        from paleoast.morphometrics.allometry import AllometryAnalyzer
        import numpy as np
        X = np.asarray(landmarks_3d, dtype=np.float64)
        if X.ndim != 3:
            raise ValueError(f"expected 3D array [n, k, d], got shape {X.shape}")
        analyzer = AllometryAnalyzer()
        result = analyzer.analyze_allometry(X, n_components=n_components or None)
        return _ok(result)
    except Exception as e:
        return _err(e)


def twoblock_pls_run(
    block_a: Any,
    block_b: Any,
    n_components: int = 0,
) -> dict:
    """
    2-Block Partial Least Squares (2B-PLS) 形态整合分析
    (Rohlf & Corti 2000)

    Args:
        block_a: 第一个形状变量块 (n_specimens, n_vars_a)
        block_b: 第二个形状变量块 (n_specimens, n_vars_b)
        n_components: PLS 组分数, 0 = 自动 (min(n_vars_a, n_vars_b, n-1))
    """
    try:
        from paleoast.morphometrics.allometry import IntegrationAnalyzer
        import numpy as np
        A = _to_matrix(block_a)
        B = _to_matrix(block_b)
        if A.ndim != 2 or B.ndim != 2:
            raise ValueError("both blocks must be 2D")
        if A.shape[0] != B.shape[0]:
            raise ValueError(f"sample count mismatch: {A.shape[0]} vs {B.shape[0]}")
        analyzer = IntegrationAnalyzer()
        n_comp = None if n_components <= 0 else n_components
        result = analyzer.analyze_pls(A, B, n_components=n_comp)
        return _ok({
            "n_specimens":           int(result.n_specimens),
            "n_components":          int(result.n_components),
            "integration_index":     float(result.integration_index),
            "singular_values":       np.asarray(result.singular_values, dtype=np.float64).tolist(),
            "covariance_explained":  np.asarray(result.covariance_explained, dtype=np.float64).tolist(),
            "cumulative_covariance": np.asarray(result.cumulative_covariance, dtype=np.float64).tolist(),
            "left_scores":           np.asarray(result.left_scores, dtype=np.float64).tolist(),
            "right_scores":          np.asarray(result.right_scores, dtype=np.float64).tolist(),
            "rv_coefficients":       np.asarray(result.rv_coefficients, dtype=np.float64).tolist(),
        })
    except Exception as e:
        return _err(e)


def evolution_rate_run(
    times: Any,
    traits: Any,
    models: Any = None,
) -> dict:
    """
    演化速率分析 (random_walk / directional / stasis + AIC 模型选择)

    Args:
        times:  时间/地层序列, 长度 n
        traits: 性状测量序列, 长度 n
        models: 要拟合的模型列表, 默认 ["random_walk", "directional", "stasis"]
    """
    try:
        from paleoast.morphometrics.evolution_rate import EvolutionRateAnalyzer
        import numpy as np
        t = np.asarray(times, dtype=np.float64).flatten()
        x = np.asarray(traits, dtype=np.float64).flatten()
        if len(t) != len(x):
            raise ValueError(f"times ({len(t)}) and traits ({len(x)}) must have same length")
        # 底层要求: trait_series 长度 n, time_intervals 长度 n-1
        intervals = np.diff(t) if len(t) > 1 else np.array([1.0])
        if models is None:
            models = ["random_walk", "directional", "stasis"]
        else:
            models = list(models)
        analyzer = EvolutionRateAnalyzer()
        result = analyzer.analyze(x, time_intervals=intervals, models=models)
        return _ok(result)
    except Exception as e:
        return _err(e)


# =============================================================================
# 系统发育扩展
# =============================================================================


def newick_parse(text: str) -> dict:
    """解析 Newick 格式树文本 — 返回树形结构"""
    try:
        def tokenize(s: str) -> list:
            tokens = []
            i = 0
            while i < len(s):
                c = s[i]
                if c in "(),:;":
                    tokens.append(c)
                    i += 1
                elif c.isspace():
                    i += 1
                else:
                    j = i
                    while j < len(s) and s[j] not in "(),:;":
                        j += 1
                    tokens.append(s[i:j])
                    i = j
            return tokens

        def parse_subtree(tokens, pos):
            children = []
            name = ""
            if pos < len(tokens) and tokens[pos] == "(":
                pos += 1
                while pos < len(tokens) and tokens[pos] != ")":
                    child, pos = parse_subtree(tokens, pos)
                    children.append(child)
                    if pos < len(tokens) and tokens[pos] == ",":
                        pos += 1
                if pos < len(tokens) and tokens[pos] == ")":
                    pos += 1
            if pos < len(tokens) and tokens[pos] not in "(),;:":
                name = tokens[pos]
                pos += 1
            length = 0.0
            if pos < len(tokens) and tokens[pos] == ":":
                pos += 1
                if pos < len(tokens):
                    try:
                        length = float(tokens[pos])
                    except ValueError:
                        length = 0.0
                    pos += 1
            node = {
                "name": name,
                "length": length,
                "is_leaf": len(children) == 0,
                "children": children,
            }
            return node, pos

        text = text.strip()
        if not text.endswith(";"):
            text = text + ";"
        tokens = tokenize(text)
        tree, _ = parse_subtree(tokens, 0)
        leaves = []
        def collect_leaves(n):
            if n["is_leaf"]:
                if n["name"]:
                    leaves.append(n["name"])
            else:
                for c in n["children"]:
                    collect_leaves(c)
        collect_leaves(tree)
        return _ok({
            "n_leaves": len(leaves),
            "leaves": leaves,
            "tree": tree,
        })
    except Exception as e:
        return _err(e)


def nj_run(distance_matrix: Any, labels: Any) -> dict:
    """Neighbor-Joining 距离法建树"""
    try:
        from paleoast.phylogenetics.distance_methods import (
            NeighborJoining, DistanceMatrix
        )
        dm = _to_matrix(distance_matrix)
        labels = list(labels)
        nested = {labels[i]: {labels[j]: float(dm[i, j]) for j in range(len(labels))}
                  for i in range(len(labels))}
        dmat = DistanceMatrix.from_dict(nested)
        nj = NeighborJoining()
        tree = nj.build(dmat)
        newick_str = ""
        if hasattr(tree, "to_newick"):
            newick_str = str(tree.to_newick())
        elif hasattr(tree, "to_string"):
            newick_str = str(tree.to_string(format="newick"))
        else:
            newick_str = str(tree)
        return _ok({
            "newick": newick_str,
            "tree": _phylo_to_dict(tree) if tree is not None else None,
        })
    except Exception as e:
        return _err(e)


# =============================================================================
# 地层学
# =============================================================================


def pcm_pic(newick: str, traits: Any) -> dict:
    """
    Phylogenetic Independent Contrasts (PIC) — Felsenstein 1985

    Args:
        newick: Newick 格式系统发育树
        traits: {tip_name: trait_value} 字典, 或 [v1, v2, ...] 顺序与叶节点一致
    """
    try:
        from paleoast.phylogenetics.pic import compute_pic
        from paleoast.phylogenetics.tree import PhyloTree
        import numpy as np
        tree = PhyloTree.from_newick(newick)
        if isinstance(traits, dict):
            trait_dict = {str(k): float(v) for k, v in traits.items()}
        else:
            arr = list(traits)
            leaves = [n.name for n in tree.root.get_leaves()]
            if len(arr) != len(leaves):
                raise ValueError(f"traits ({len(arr)}) must match leaves ({len(leaves)})")
            trait_dict = {leaves[i]: float(arr[i]) for i in range(len(leaves))}
        contrasts, pairs = compute_pic(tree, trait_dict)
        return _ok({
            "contrasts":      [float(c) for c in contrasts],
            "contrast_pairs":  [(str(a), str(b)) for a, b in pairs],
            "n_contrasts":    len(contrasts),
        })
    except Exception as e:
        return _err(e)


def pcm_blomberg_k(newick: str, traits: Any, n_permutations: int = 999) -> dict:
    """
    Blomberg's K — 谱系信号度量 (Blomberg et al. 2003)

    Args:
        newick: Newick 格式系统发育树
        traits: {tip_name: trait_value} 字典, 或按叶节点顺序的列表
        n_permutations: 置换检验次数
    """
    try:
        from paleoast.phylogenetics.signal import blomberg_k
        from paleoast.phylogenetics.tree import PhyloTree
        import numpy as np
        tree = PhyloTree.from_newick(newick)
        if isinstance(traits, dict):
            trait_dict = {str(k): float(v) for k, v in traits.items()}
        else:
            arr = list(traits)
            leaves = [n.name for n in tree.root.get_leaves()]
            if len(arr) != len(leaves):
                raise ValueError(f"traits ({len(arr)}) must match leaves ({len(leaves)})")
            trait_dict = {leaves[i]: float(arr[i]) for i in range(len(leaves))}
        result = blomberg_k(tree, trait_dict, n_permutations=n_permutations)
        return _ok({
            "K":               float(result.K),
            "K_pvalue":        float(result.K_pvalue),
            "n_taxa":          int(result.n_taxa),
            "n_permutations":  int(n_permutations),
        })
    except Exception as e:
        return _err(e)


def pagel_lambda_run(newick: str, traits: Any) -> dict:
    """
    Pagel's λ 谱系信号度量 (Pagel 1999, Nature)
    λ=0 表示无谱系信号 (性状独立), λ=1 表示符合 BM

    Args:
        newick: Newick 格式系统发育树
        traits: {tip_name: trait_value} 字典, 或按叶节点顺序的列表
    """
    try:
        from paleoast.phylogenetics.signal import pagel_lambda
        from paleoast.phylogenetics.tree import PhyloTree
        tree = PhyloTree.from_newick(newick)
        if isinstance(traits, dict):
            trait_dict = {str(k): float(v) for k, v in traits.items()}
        else:
            arr = list(traits)
            leaves = [n.name for n in tree.root.get_leaves()]
            if len(arr) != len(leaves):
                raise ValueError(f"traits ({len(arr)}) must match leaves ({len(leaves)})")
            trait_dict = {leaves[i]: float(arr[i]) for i in range(len(leaves))}
        result = pagel_lambda(tree, trait_dict)
        return _ok({
            "lambda_":         None if result.lambda_ is None else float(result.lambda_),
            "lambda_pvalue":   None if result.lambda_pvalue is None else float(result.lambda_pvalue),
            "log_likelihood":  None if result.log_likelihood is None else float(result.log_likelihood),
            "AIC":             None if result.AIC is None else float(result.AIC),
            "n_taxa":          int(result.n_taxa),
        })
    except Exception as e:
        return _err(e)
# =============================================================================


def coniss_run(
    values: Any,
    n_zones: int = 4,
    compute_broken_stick: bool = False,
) -> dict:
    """
    CONISS 约束增量聚类 (Constrained Incremental Sum of Squares)

    Args:
        values: 2D 数组 (n_levels × n_variables) — 化石丰度矩阵
        n_zones: 要划分的带数
        compute_broken_stick: 是否附带 broken-stick 显著性检验
    """
    try:
        from paleoast.stratigraphy.coniss import CONISSAnalyzer
        X = _to_matrix(values)
        if X.ndim != 2:
            raise ValueError(f"expected 2D abundance matrix, got {X.ndim}D")
        analyzer = CONISSAnalyzer()
        result, broken_stick = analyzer.analyze(
            X,
            n_zones=n_zones,
            compute_broken_stick=compute_broken_stick,
        )
        return _ok({
            "n_zones":       int(result.n_zones),
            "zone_labels":   [int(x) for x in result.zone_labels],
            "iss_total":     float(result.iss_total),
            "iss_by_zone":   [float(x) for x in result.iss_by_zone],
            "broken_stick":  broken_stick,
        })
    except Exception as e:
        return _err(e)


def circular_mean(angles_deg: Any) -> dict:
    """
    方向统计 (Circular Statistics) — 平均方向 + Rayleigh 检验
    """
    try:
        from paleoast.stratigraphy.directional import DirectionalAnalyzer
        import numpy as np
        a = np.asarray(angles_deg, dtype=np.float64)
        analyzer = DirectionalAnalyzer()
        result = analyzer.analyze(a)
        return _ok(result)
    except Exception as e:
        return _err(e)


def isotope_series(
    times: Any,
    d13c: Any,
    d18o: Any = None,
    detect_excursions: bool = True,
    excursion_threshold: float = 2.0,
) -> dict:
    """
    同位素序列分析 (δ¹³C / δ¹⁸O) — Excursion 检测 + 相关性

    Args:
        times: 时间或地层层位序列, 长度 n
        d13c:  δ¹³C 值序列, 长度 n
        d18o:  δ¹⁸O 值序列 (可选), 长度 n
        detect_excursions: 是否检测 excursion 事件
        excursion_threshold: excursion 检测阈值 (标准差倍数)
    """
    try:
        from paleoast.stratigraphy.isotope_analysis import IsotopeAnalyzer, IsotopeData
        import numpy as np
        age = np.asarray(times, dtype=np.float64).flatten()
        c = np.asarray(d13c, dtype=np.float64).flatten()
        o = np.asarray(d18o, dtype=np.float64).flatten() if d18o is not None else None
        if len(age) != len(c):
            raise ValueError(f"times ({len(age)}) and d13c ({len(c)}) must have same length")
        # IsotopeData 必须有 depth 和 age, 这里用 age 作为 depth 近似
        data = IsotopeData(depth=age.copy(), age=age, d13C=c, d18O=o)
        analyzer = IsotopeAnalyzer()
        result = analyzer.analyze(
            data,
            detect_excursions=detect_excursions,
            excursion_threshold=excursion_threshold,
        )
        excursions = [
            {
                "isotope":     e.isotope,
                "start_age":   float(e.start_age),
                "end_age":     float(e.end_age),
                "magnitude":   float(e.magnitude),
                "peak_value":  float(e.peak_value),
            }
            for e in result.excursions
        ]
        correlations = {
            f"{a}-{b}": {"r": float(r), "p": float(p)}
            for (a, b), (r, p) in result.correlations.items()
        }
        return _ok({
            "n_points":      int(len(age)),
            "n_excursions":  len(excursions),
            "excursions":    excursions,
            "correlations":  correlations,
        })
    except Exception as e:
        return _err(e)


def markov_run(sequence: Any) -> dict:
    """
    马尔可夫链状态转移概率估计
    """
    try:
        from paleoast.stratigraphy.markov import MarkovAnalyzer
        import numpy as np
        s = np.asarray(sequence, dtype=int).flatten()
        analyzer = MarkovAnalyzer()
        result = analyzer.analyze(s)
        return _ok(result)
    except Exception as e:
        return _err(e)


# =============================================================================
# 宏演化
# =============================================================================


def cohort_survivorship(
    fossil_records: Any,
    intervals: Any,
    confidence_level: float = 0.95,
) -> dict:
    """
    群组存活曲线 (Cohort Survivorship Analysis) — Foote 边界交叉法

    Args:
        fossil_records: list of (origin_time, extinction_time) tuples, e.g. [(10, 5), (8, 3)]
                        时间从老到新或新到老都可
        intervals:      list of (t_start, t_end) tuples, e.g. [(0, 5), (5, 10)]
        confidence_level: 置信水平
    """
    try:
        from paleoast.macroevolution.cohort import analyze_cohort_survivorship
        records = [(float(o), float(e)) for o, e in fossil_records]
        ivs = [(float(t1), float(t2)) for t1, t2 in intervals]
        if len(records) == 0:
            raise ValueError("fossil_records must not be empty")
        if len(ivs) == 0:
            raise ValueError("intervals must not be empty")
        for i, (o, e) in enumerate(records):
            if o == e:
                raise ValueError(f"record {i}: origin_time ({o}) must differ from extinction_time ({e})")
        for i, (t1, t2) in enumerate(ivs):
            if t1 >= t2:
                raise ValueError(f"interval {i}: t_start ({t1}) must be < t_end ({t2})")
        result = analyze_cohort_survivorship(records, ivs, confidence_level=confidence_level)
        return _ok({
            "n_intervals":         len(result.intervals),
            "survival_rates":      [float(r) for r in result.survival_rates],
            "origination_rates":   [float(r) for r in result.origination_rates],
            "extinction_rates":    [float(r) for r in result.extinction_rates],
            "extinction_probs":    [float(p) for p in result.extinction_probs],
            "rate_ratio":          [float(r) for r in result.get_rate_ratio()],
        })
    except Exception as e:
        return _err(e)


def diversity_dynamics(times: Any, diversities: Any, model: str = "logistic") -> dict:
    """
    多样性动态 (Exponential / Logistic 增长模型拟合)
    """
    try:
        from paleoast.macroevolution.diversity import DiversityDynamics
        import numpy as np
        t = np.asarray(times, dtype=np.float64).flatten()
        d = np.asarray(diversities, dtype=np.float64).flatten()
        if len(t) != len(d):
            raise ValueError(f"times ({len(t)}) and diversities ({len(d)}) must have same length")
        analyzer = DiversityDynamics()
        if model == "logistic":
            params = analyzer.fit_logistic_model(t, d)
            r, K, N0 = params
            return _ok({
                "model": "logistic",
                "r":  float(r),
                "K":  float(K),
                "N0": float(N0),
            })
        else:
            params = analyzer.fit_exponential_model(t, d)
            r, N0 = params
            return _ok({
                "model": "exponential",
                "r":  float(r),
                "N0": float(N0),
            })
    except Exception as e:
        return _err(e)


def extinction_confidence(
    lad_positions: Any,
    sampling_interval: float = 1.0,
    detection_probability: float = 1.0,
    confidence_level: float = 0.95,
    method: str = "marshall",
) -> dict:
    """
    灭绝置信区间 (Marshall 1990 / Strauss & Sadler 1989)

    Args:
        lad_positions: 1D 数组, 各分类单元最后出现的层位 (从 0 开始计数)
        sampling_interval: 层与层之间的厚度/时间间隔
        detection_probability: 单层采样到化石的概率
        confidence_level: 置信水平
        method: "marshall" (Poisson 模型) 或 "strauss_sadler" (反向生存模型)
    """
    try:
        from paleoast.stratigraphy.extinction import ExtinctionIntervalAnalyzer
        import numpy as np
        lads = np.asarray(lad_positions, dtype=np.float64).flatten()
        if len(lads) == 0:
            raise ValueError("lad_positions must not be empty")
        analyzer = ExtinctionIntervalAnalyzer()
        result = analyzer.analyze(
            lad_positions=lads,
            sampling_interval=sampling_interval,
            detection_probability=detection_probability,
            confidence_level=confidence_level,
            method=method,
        )
        return _ok(result)
    except Exception as e:
        return _err(e)


# =============================================================================
# 生态
# =============================================================================


def beta_diversity(values: Any, method: str = "jaccard") -> dict:
    """
    Beta 多样性分解 (turnover / nestedness) — Baselga 2012 框架

    Args:
        values: 2D 数组 (n_samples × n_species) 丰度矩阵
        method: "jaccard" 或 "sorensen"
    """
    try:
        from paleoast.ecology.beta_diversity import BetaDiversityAnalyzer
        X = _to_matrix(values)
        if X.ndim != 2:
            raise ValueError(f"expected 2D abundance matrix, got {X.ndim}D")
        analyzer = BetaDiversityAnalyzer()
        result = analyzer.decompose_beta_diversity(X, metric=method)
        return _ok(result)
    except Exception as e:
        return _err(e)


def null_model_cscore(values: Any, n_permutations: int = 999) -> dict:
    """
    零模型 C-score (检验物种共现的非随机性 — Stone & Roberts 1990)

    Args:
        values: 2D 0/1 矩阵 (n_species × n_sites)
        n_permutations: 随机化置换次数 (默认 999)
    """
    try:
        from paleoast.ecology.null_models import NullModelAnalyzer
        X = _to_matrix(values)
        if X.ndim != 2:
            raise ValueError(f"expected 2D presence/absence matrix, got {X.ndim}D")
        analyzer = NullModelAnalyzer()
        result = analyzer.analyze(X, metric="c_score", n_permutations=n_permutations)
        return _ok({
            "observed_score":            float(result.observed_score),
            "mean_simulated":            float(result.mean_simulated),
            "std_simulated":             float(result.std_simulated),
            "standardized_effect_size":  float(result.standardized_effect_size),
            "p_value":                   float(result.p_value),
            "n_permutations":            int(result.n_permutations),
            "n_species":                 int(result.n_species),
            "n_sites":                   int(result.n_sites),
        })
    except Exception as e:
        return _err(e)


# =============================================================================
# 数据加载
# =============================================================================


def csv_load(
    file_path: str,
    delimiter: str = ",",
    has_header: bool = True,
    has_row_labels: bool = False,
    missing_value: str = "",
) -> dict:
    """
    加载 CSV 文件
    """
    try:
        from paleoast.parsers.dat_parser import parse_dat
        dm = parse_dat(
            file_path,
            delimiter=delimiter,
            has_header=has_header,
            has_row_labels=has_row_labels,
            missing_value=missing_value or None,
        )
        return _ok({
            "data":       dm.data.tolist(),
            "row_labels": dm.row_labels,
            "col_labels": dm.col_labels,
            "n_rows":     int(dm.data.shape[0]),
            "n_cols":     int(dm.data.shape[1]),
        })
    except Exception as e:
        return _err(e)


def tps_parse(file_path: str) -> dict:
    """
    解析 TPS 形态学文件
    """
    try:
        from paleoast.parsers.tps_parser import parse_tps
        result = parse_tps(file_path)
        return _ok(result)
    except Exception as e:
        return _err(e)


def newick_load(file_path: str) -> dict:
    """从文件加载 Newick 树"""
    try:
        with open(file_path, "r", encoding="utf-8") as f:
            text = f.read().strip()
        return newick_parse(text)
    except Exception as e:
        return _err(e)


# =============================================================================
# 鸢尾花示例 (用于开屏演示)
# =============================================================================


def demo_iris() -> dict:
    """
    返回内置的演示数据 (替代 sklearn.datasets.load_iris, 避免大依赖)
    数据: 150 个样本 × 4 个特征 (花萼长/宽, 花瓣长/宽) + 3 个 setosa/versicolor/virginica
    """
    from paleoast.paleoast_api_demo_data import IRIS_DATA, IRIS_LABELS
    return {
        "ok": True,
        "data": {
            "values":        IRIS_DATA,        # 150 × 4
            "labels":        IRIS_LABELS,      # 150
            "label_set":     sorted(set(IRIS_LABELS)),
            "feature_names": ["sepal_length", "sepal_width", "petal_length", "petal_width"],
        }
    }


# =============================================================================
# 实用工具
# =============================================================================


def matrix_summary(values: Any) -> dict:
    """
    矩阵基本统计
    """
    try:
        X = _to_matrix(values)
        # 防 n=1 时 std ddof=1 -> NaN: n=1 时退化为 ddof=0, 等同单值 0
        n_rows = int(X.shape[0]) if X.ndim > 0 else 0
        n_cols = int(X.shape[1]) if X.ndim > 1 else 1
        if n_rows < 2:
            # n=1 时用 ddof=0 避免 NaN (n=1 样本 std 天然 0)
            std_vals = X.std(axis=0, ddof=0) if n_rows >= 1 else np.zeros(n_cols)
        else:
            std_vals = X.std(axis=0, ddof=1)
        return _ok({
            "n_rows":  n_rows,
            "n_cols":  n_cols,
            "mean":    X.mean(axis=0).tolist() if n_rows >= 1 else [0.0] * n_cols,
            "std":     np.asarray(std_vals, dtype=np.float64).tolist(),
            "min":     X.min(axis=0).tolist() if n_rows >= 1 else [0.0] * n_cols,
            "max":     X.max(axis=0).tolist() if n_rows >= 1 else [0.0] * n_cols,
            "missing_count": np.isnan(X).sum(axis=0).astype(int).tolist(),
        })
    except Exception as e:
        return _err(e)


# =============================================================================
# 补充 API — 阶段 100% 移植 (B 阶段 B7)
# =============================================================================


# ---- 形态测量补充 ----

def efa_run(
    contour: Any,
    n_harmonics: int = 10,
    n_points: int = 200,
) -> dict:
    """
    椭圆傅里叶分析 (Elliptic Fourier Analysis, Kuhl & Giardina 1982)

    Args:
        contour: 2D 数组 (n_points, 2) 闭合轮廓坐标
        n_harmonics: 谐波数
        n_points: 重建点数
    """
    try:
        from paleoast.morphometrics.efa import EFAAnalyzer
        import numpy as np
        X = np.asarray(contour, dtype=np.float64)
        if X.ndim != 2 or X.shape[1] != 2:
            raise ValueError(f"expected (n, 2) contour, got {X.shape}")
        analyzer = EFAAnalyzer()
        result = analyzer.analyze(X, n_harmonics=n_harmonics, n_points=n_points)
        return _ok({
            "n_harmonics": int(result.n_harmonics),
            "n_points":    int(result.n_points),
            "a0":          float(result.a0),
            "c0":          float(result.c0),
            "coefficients": result.coefficients.tolist() if hasattr(result.coefficients, "tolist") else list(result.coefficients),
            "harmonics": [
                {
                    "n": int(h.n),
                    "a": float(h.a), "b": float(h.b),
                    "c": float(h.c), "d": float(h.d),
                } for h in result.harmonics
            ],
        })
    except Exception as e:
        return _err(e)


def eigenshape_run(
    efa_coefficients_list: Any,
    n_components: int = 2,
) -> dict:
    """
    特征形状分析 (Eigenshape Analysis, Lohmann 1983)

    Args:
        efa_coefficients_list: list of 2D 数组, 每个标本的 EFA 系数 (n_harmonics, 4)
        n_components: 保留的特征形状分量数
    """
    try:
        from paleoast.morphometrics.efa import EigenshapeAnalyzer
        import numpy as np
        coefs = [np.asarray(c, dtype=np.float64) for c in efa_coefficients_list]
        analyzer = EigenshapeAnalyzer()
        result = analyzer.analyze(coefs, n_components=n_components)
        return _ok({
            "n_specimens":         int(result.n_specimens),
            "n_components":        int(result.n_components),
            "scores":              result.scores.tolist() if hasattr(result.scores, "tolist") else list(result.scores),
            "eigenvalues":         result.eigenvalues.tolist() if hasattr(result.eigenvalues, "tolist") else list(result.eigenvalues),
            "explained_variance":  (result.explained_variance / 100.0).tolist() if hasattr(result.explained_variance, "tolist") else [v / 100.0 for v in result.explained_variance],
            "cumulative_variance": (result.cumulative_variance / 100.0).tolist() if hasattr(result.cumulative_variance, "tolist") else [v / 100.0 for v in result.cumulative_variance],  # 已在 pca_run 里显式处理, 此行是占位
        })
    except Exception as e:
        return _err(e)


def relative_warps_run(
    aligned_configurations: Any,
    n_components: int = 2,
) -> dict:
    """
    相对扭曲分析 (Relative Warps Analysis, Bookstein 1991)

    Args:
        aligned_configurations: 3D 数组 (n_specimens, n_landmarks, n_dims) GPA 对齐后的坐标
        n_components: 保留的相对扭曲分量数
    """
    try:
        from paleoast.morphometrics.relative_warps import RelativeWarpsAnalyzer
        import numpy as np
        X = np.asarray(aligned_configurations, dtype=np.float64)
        if X.ndim != 3:
            raise ValueError(f"expected 3D array, got {X.shape}")
        analyzer = RelativeWarpsAnalyzer()
        result = analyzer.analyze(X, n_components=n_components)
        return _ok({
            # RelativeWarpsResult 实际字段: relative_warps, eigenvalues, explained_variance, cumulative_variance, eigenvectors, mean_shape, n_components, n_landmarks, n_dims
            "n_specimens":         int(np.asarray(result.relative_warps).shape[0]) if hasattr(result, "relative_warps") else int(X.shape[0]),
            "n_landmarks":         int(getattr(result, "n_landmarks", X.shape[1])),
            "n_dims":              int(getattr(result, "n_dims", X.shape[2])),
            "n_components":        int(getattr(result, "n_components", n_components)),
            "relative_warps":      np.asarray(getattr(result, "relative_warps", []), dtype=np.float64).tolist(),
            "eigenvalues":         np.asarray(getattr(result, "eigenvalues", []), dtype=np.float64).tolist(),
            "explained_variance":  np.asarray(getattr(result, "explained_variance", []), dtype=np.float64).tolist(),
            "cumulative_variance": np.asarray(getattr(result, "cumulative_variance", []), dtype=np.float64).tolist(),
            "mean_shape":          np.asarray(getattr(result, "mean_shape", []), dtype=np.float64).tolist(),
        })
    except Exception as e:
        return _err(e)


# ---- 系统发育比较方法 (PCM) 补充 ----

def ancestral_states_run(
    newick: str,
    traits: Any,
    model: str = "bm",
) -> dict:
    """
    祖先状态重建 (Ancestral State Reconstruction)

    Args:
        newick: Newick 格式系统发育树
        traits: {tip_name: trait_value} 字典
        model: "bm" (Brownian Motion) 或 "ou" (Ornstein-Uhlenbeck)
    """
    try:
        from paleoast.statistics.pcm import PCMAnalyzer
        from paleoast.phylogenetics.tree import PhyloTree
        if isinstance(traits, dict):
            trait_dict = {str(k): float(v) for k, v in traits.items()}
        else:
            arr = list(traits)
            tree_tmp = PhyloTree.from_newick(newick)
            leaves = [n.name for n in tree_tmp.root.get_leaves()]
            if len(arr) != len(leaves):
                raise ValueError(f"traits ({len(arr)}) must match leaves ({len(leaves)})")
            trait_dict = {leaves[i]: float(arr[i]) for i in range(len(leaves))}
        tree = PhyloTree.from_newick(newick)
        analyzer = PCMAnalyzer()
        result = analyzer.reconstruct_ancestral_states(tree, trait_dict, model=model)
        return _ok({
            "model":       result.model,
            "node_names":  list(result.node_names),
            "node_states": {k: float(v) for k, v in result.node_states.items()},
            "tip_values":  {k: float(v) for k, v in result.tip_values.items()},
            "ou_alpha":    float(result.ou_alpha) if result.ou_alpha is not None else None,
            "ou_theta":    float(result.ou_theta) if result.ou_theta is not None else None,
        })
    except Exception as e:
        return _err(e)


def phylo_anova_run(
    newick: str,
    traits: Any,
    group_labels: Any,
    n_permutations: int = 999,
) -> dict:
    """
    系统发育 ANOVA (Phylogenetic ANOVA, Garland et al. 1993)

    Args:
        newick: Newick 格式系统发育树
        traits: {tip_name: trait_value} 字典
        group_labels: {tip_name: group_name} 字典
        n_permutations: 置换次数
    """
    try:
        from paleoast.statistics.pcm import PCMAnalyzer
        from paleoast.phylogenetics.tree import PhyloTree
        if isinstance(traits, dict):
            trait_dict = {str(k): float(v) for k, v in traits.items()}
        else:
            arr = list(traits)
            tree_tmp = PhyloTree.from_newick(newick)
            leaves = [n.name for n in tree_tmp.root.get_leaves()]
            if len(arr) != len(leaves):
                raise ValueError(f"traits ({len(arr)}) must match leaves ({len(leaves)})")
            trait_dict = {leaves[i]: float(arr[i]) for i in range(len(leaves))}
        if isinstance(group_labels, dict):
            gl_dict = {str(k): str(v) for k, v in group_labels.items()}
        else:
            arr = list(group_labels)
            if len(arr) != len(trait_dict):
                raise ValueError(f"group_labels ({len(arr)}) must match traits ({len(trait_dict)})")
            gl_dict = {k: str(arr[i]) for i, k in enumerate(trait_dict.keys())}
        tree = PhyloTree.from_newick(newick)
        analyzer = PCMAnalyzer()
        result = analyzer.phylogenetic_anova(tree, trait_dict, gl_dict, n_permutations=n_permutations)
        return _ok({
            "f_statistic":     float(result.f_statistic),
            "p_value":         float(result.p_value),
            "n_permutations":  int(result.n_permutations),
            "n_groups":        len(result.groups),
            "groups":          list(result.groups),
            "ss_between":      float(result.ss_between),
            "ss_within":       float(result.ss_within),
            "ms_between":      float(result.ms_between),
            "ms_within":       float(result.ms_within),
        })
    except Exception as e:
        return _err(e)


# ---- 生态学补充 ----

def she_run(abundances: Any) -> dict:
    """
    SHE 分析 (SHE Analysis, Buzas & Hayek 1998)
    S = 物种丰富度, H = Shannon 信息熵, E = Pielou 均匀度
    随累积样本量变化的关系

    Args:
        abundances: 1D 数组 (一个群落) 或 2D (多个样本)
    """
    try:
        from paleoast.ecology.advanced import SHEAnalyzer
        import numpy as np
        X = np.asarray(abundances, dtype=np.float64)
        if X.ndim == 1:
            X = X.reshape(1, -1)
        analyzer = SHEAnalyzer()
        result = analyzer.analyze(X)
        return _ok({
            "n_points":   int(len(result.sample_sizes)),
            "sample_sizes": [int(s) for s in result.sample_sizes.tolist()] if hasattr(result.sample_sizes, "tolist") else list(result.sample_sizes),
            "s_values":   [float(v) for v in result.s_values.tolist()] if hasattr(result.s_values, "tolist") else list(result.s_values),
            "h_values":   [float(v) for v in result.h_values.tolist()] if hasattr(result.h_values, "tolist") else list(result.h_values),
            "e_values":   [float(v) for v in result.e_values.tolist()] if hasattr(result.e_values, "tolist") else list(result.e_values),
        })
    except Exception as e:
        return _err(e)


def abundance_models_run(abundances: Any) -> dict:
    """
    种多度分布拟合 (Species-Abundance Distribution Models)

    拟合 4 个理论分布并按 AIC 排序:
      - log_normal (Preston 1948)
      - geometric series (Motomura 1932)
      - broken stick (MacArthur 1957)
      - log-series (Fisher 1943)

    Args:
        abundances: 1D 数组, 物种按丰度降序排列
    """
    try:
        from paleoast.ecology.advanced import AbundanceModelFitter
        import numpy as np
        x = np.asarray(abundances, dtype=np.float64).flatten()
        if (x > 0).sum() < 3:
            raise ValueError("need at least 3 positive abundance values")
        x = x[x > 0]
        x = np.sort(x)[::-1]
        fitter = AbundanceModelFitter()
        results = fitter.fit_all(x)
        # 按 AIC 排序
        sorted_models = sorted(results.items(), key=lambda kv: kv[1].aic)
        models_data = []
        for name, fit in sorted_models:
            models_data.append({
                "name":       name,
                "model_name": fit.model_name,
                "r_squared":  float(fit.r_squared),
                "aic":        float(fit.aic),
                "parameters": {k: float(v) for k, v in fit.parameters.items()},
            })
        return _ok({
            "best_model":   sorted_models[0][0] if sorted_models else None,
            "n_models":     len(models_data),
            "models":       models_data,
        })
    except Exception as e:
        return _err(e)


# ---- 统计 / 多元补充 ----

def simper_run(
    values: Any,
    groups: Any,
    variable_names: Any = None,
    metric: str = "bray_curtis",
) -> dict:
    """
    SIMPER 分析 (Similarity Percentages, Clarke 1993)
    识别对组间差异贡献最大的物种/变量

    Args:
        values: 2D 数组 (n_samples × n_variables)
        groups: list[int] 样本分组
        variable_names: 可选, list[str] 变量名
        metric: 距离度量
    """
    try:
        from paleoast.statistics.simper import SimperAnalyzer
        import numpy as np
        X = np.asarray(values, dtype=np.float64)
        _validate_2d(X, "values", min_rows=2, min_cols=1)
        g = [int(x) for x in groups]
        _validate_groups(g, X.shape[0], "groups")
        unique_groups = set(g)
        if len(unique_groups) < 2:
            raise ValueError(f"need at least 2 distinct groups, got {len(unique_groups)}")
        var_names = list(variable_names) if variable_names else None
        analyzer = SimperAnalyzer()
        result = analyzer.analyze(X, g, variable_names=var_names, metric=metric)
        # VariableContribution 实际字段: name, index, average, std, cumulative, ratio, group_mean_a, group_mean_b
        contribs = []
        for c in result.contributions:
            contribs.append({
                "name":        str(getattr(c, "name", "?")),
                "index":       int(getattr(c, "index", 0)),
                "average":     float(getattr(c, "average", 0.0)),
                "std":         float(getattr(c, "std", 0.0)),
                "cumulative":  float(getattr(c, "cumulative", 0.0)),
                "ratio":       float(getattr(c, "ratio", 0.0)),
                "group_mean_a": float(getattr(c, "group_mean_a", 0.0)),
                "group_mean_b": float(getattr(c, "group_mean_b", 0.0)),
            })
        # 按贡献度降序
        contribs.sort(key=lambda x: -x["average"])
        return _ok({
            "n_groups":             int(result.n_groups),
            "n_variables":          int(result.n_variables),
            "metric":               result.metric,
            "overall_dissimilarity": float(result.overall_dissimilarity),
            "group_pairs":          [list(p) for p in result.group_pairs],
            "top_contributors":     contribs[:10],
        })
    except Exception as e:
        return _err(e)


def spectral_run(
    times: Any,
    values: Any,
    frequency_range: Any = None,
    n_frequencies: int = 1000,
) -> dict:
    """
    频谱分析 (Lomb-Scargle Periodogram, Scargle 1982)
    不等间距时间序列的周期检测 (化石丰度常用)

    Args:
        times: 时间序列
        values: 测量值
        frequency_range: (f_min, f_max) 或 None 自动
        n_frequencies: 频率点数
    """
    try:
        from paleoast.stratigraphy.spectral_analysis import SpectralAnalyzer
        import numpy as np
        t = np.asarray(times, dtype=np.float64).flatten()
        v = np.asarray(values, dtype=np.float64).flatten()
        if len(t) != len(v):
            raise ValueError(f"times ({len(t)}) and values ({len(v)}) must have same length")
        if len(t) < 5:
            raise ValueError("need at least 5 data points")
        fr = tuple(frequency_range) if frequency_range is not None else None
        analyzer = SpectralAnalyzer()
        result = analyzer.analyze(t, v, frequency_range=fr, n_frequencies=n_frequencies)
        return _ok({
            "n_frequencies":   int(len(result.frequencies)),
            "frequencies":     result.frequencies.tolist() if hasattr(result.frequencies, "tolist") else list(result.frequencies),
            "periods":         result.periods.tolist() if hasattr(result.periods, "tolist") else list(result.periods),
            "power":           result.power.tolist() if hasattr(result.power, "tolist") else list(result.power),
            "peak_frequency":  float(result.peak_frequency) if result.peak_frequency is not None else None,
            "peak_period":     float(result.peak_period) if result.peak_period is not None else None,
            "peak_power":      float(result.peak_power) if result.peak_power is not None else None,
        })
    except Exception as e:
        return _err(e)


def ripley_k_run(
    coords: Any,
    r_max: float = None,
    n_r_values: int = 50,
    n_simulations: int = 99,
) -> dict:
    """
    空间点格局 Ripley K 函数 (Ripley 1976, 1981)
    检验化石点空间分布: 聚集/随机/规则

    Args:
        coords: 2D 数组 (n_points, 2) 空间坐标
        r_max: 最大距离, 默认自动
        n_r_values: r 值个数
        n_simulations: 蒙特卡洛次数
    """
    try:
        from paleoast.statistics.spatial import RipleyKAnalyzer
        import numpy as np
        X = np.asarray(coords, dtype=np.float64)
        if X.ndim != 2 or X.shape[1] != 2:
            raise ValueError(f"expected (n, 2) coords, got {X.shape}")
        if X.shape[0] < 10:
            raise ValueError("need at least 10 points for Ripley K")
        analyzer = RipleyKAnalyzer()
        result = analyzer.analyze(X, r_max=r_max, n_r_values=n_r_values, n_simulations=n_simulations)
        # SpatialResult 实际字段: r_values, k_values, l_values, envelope_upper, envelope_lower, point_coords, n_points, area, n_simulations, interpretation
        # CSR 期望值 K(r) = π r²
        import math
        r_arr = np.asarray(result.r_values, dtype=np.float64)
        k_expected = (math.pi * r_arr ** 2).tolist()
        return _ok({
            "n_points":       int(X.shape[0]),
            "r_values":       r_arr.tolist(),
            "k_observed":     np.asarray(result.k_values, dtype=np.float64).tolist(),
            "k_expected":     k_expected,
            "l_values":       np.asarray(result.l_values, dtype=np.float64).tolist(),
            "k_envelope_upper": np.asarray(result.envelope_upper, dtype=np.float64).tolist(),
            "k_envelope_lower": np.asarray(result.envelope_lower, dtype=np.float64).tolist(),
            "n_simulations":  int(result.n_simulations),
            "area":           float(result.area),
            "interpretation": str(result.interpretation),
        })
    except Exception as e:
        return _err(e)


def rose_diagram_run(
    angles_deg: Any,
    n_bins: int = 12,
) -> dict:
    """
    玫瑰图分箱 (Rose Diagram Binning, 方向统计可视化前置)

    Args:
        angles_deg: 1D 数组, 方向角度 (度)
        n_bins: 分箱数
    """
    try:
        import numpy as np
        angles = np.asarray(angles_deg, dtype=np.float64).flatten() % 360
        if len(angles) == 0:
            raise ValueError("angles_deg must not be empty")
        bin_width = 360.0 / n_bins
        edges = np.arange(0, 360 + bin_width, bin_width)
        counts, _ = np.histogram(angles, bins=edges)
        centers = edges[:-1] + bin_width / 2
        # 归一化为比例
        proportions = counts / counts.sum() if counts.sum() > 0 else counts
        return _ok({
            "n_angles":     int(len(angles)),
            "n_bins":       int(n_bins),
            "bin_centers":  [float(c) for c in centers.tolist()],
            "counts":       [int(c) for c in counts.tolist()],
            "proportions":  [float(p) for p in proportions.tolist()],
            "bin_width":    float(bin_width),
        })
    except Exception as e:
        return _err(e)


# ---- 数据预处理 ----

def impute_missing_run(
    values: Any,
    method: str = "knn",
    k: int = 5,
) -> dict:
    """
    缺失值插补 (Imputation)
      - "mean": 列均值
      - "median": 列中位数
      - "knn": K-近邻 (k 默认 5)
      - "remove_rows": 删除含 NaN 的行
      - "remove_columns": 删除含 NaN 的列

    Args:
        values: 2D 数组, 含 NaN
        method: 插补方法
        k: KNN 邻居数
    """
    try:
        from paleoast.config.imputation import (
            impute, ImputationMethod, impute_knn, impute_mean, impute_median,
            remove_rows_with_nan, remove_columns_with_nan
        )
        import numpy as np
        X = np.asarray(values, dtype=np.float64)
        if X.ndim != 2:
            raise ValueError(f"expected 2D, got {X.shape}")
        n_nan_before = int(np.isnan(X).sum())
        if n_nan_before == 0:
            return _ok({
                "method":      method,
                "n_nan_before": 0,
                "n_nan_after": 0,
                "n_rows_before": int(X.shape[0]),
                "n_rows_after":  int(X.shape[0]),
                "data":        X.tolist(),
            })
        method_map = {
            "mean": ImputationMethod.MEAN,
            "median": ImputationMethod.MEDIAN,
            "knn": ImputationMethod.KNN,
            "remove_rows": ImputationMethod.REMOVE_ROWS,
            "remove_columns": ImputationMethod.REMOVE_COLUMNS,
        }
        if method not in method_map:
            raise ValueError(f"unknown method: {method}. Choose from {list(method_map)}")
        if method == "knn":
            result = impute_knn(X, k=k)
        elif method == "mean":
            result = impute_mean(X)
        elif method == "median":
            result = impute_median(X)
        elif method == "remove_rows":
            result = remove_rows_with_nan(X)
        elif method == "remove_columns":
            result = remove_columns_with_nan(X)
        # 兼容 dataclass 包装与裸 ndarray
        result_data = getattr(result, "data", result)
        n_nan_after = int(np.isnan(result_data).sum()) if hasattr(result_data, "dtype") and result_data.dtype.kind == 'f' else 0
        return _ok({
            "method":        method,
            "n_nan_before":  n_nan_before,
            "n_nan_after":   n_nan_after,
            "n_rows_before": int(X.shape[0]),
            "n_rows_after":  int(result_data.shape[0]),
            "data":          result_data.tolist(),
        })
    except Exception as e:
        return _err(e)


def transform_run(
    values: Any,
    method: str = "hellinger",
) -> dict:
    """
    数据变换 (Data Transformation)
      - "log": log(x + 1) 自然对数
      - "log10": log10(x + 1)
      - "sqrt": 平方根
      - "zscore": z-score 标准化 (列)
      - "hellinger": Hellinger 变换 sqrt(x / sum(x)) (生态学常用)
      - "wisconsin": Wisconsin 双标准化 (除以列最大值再除以行和)
      - "boxcox": Box-Cox 变换 (单列)

    Args:
        values: 2D 数组
        method: 变换方法
    """
    try:
        from paleoast.utils.transformations import (
            log_transform, sqrt_transform, zscore_standardize,
            hellinger_transform, wisconsin_double_standardize, boxcox_transform
        )
        import numpy as np
        X = np.asarray(values, dtype=np.float64)
        if X.ndim != 2:
            raise ValueError(f"expected 2D, got {X.shape}")
        if method == "log":
            Y = log_transform(X, base=2.71828, offset=1.0)
        elif method == "log10":
            Y = log_transform(X, base=10.0, offset=1.0)
        elif method == "sqrt":
            Y = sqrt_transform(X)
        elif method == "zscore":
            Y = zscore_standardize(X)
        elif method == "hellinger":
            Y = hellinger_transform(X)
        elif method == "wisconsin":
            Y = wisconsin_double_standardize(X)
        elif method == "boxcox":
            # 选方差最大的列
            col = int(np.nanvar(X, axis=0).argmax())
            Y_col, lam, _ = boxcox_transform(X, column=col, lambda_val=None)
            Y = X.copy()
            Y[:, col] = Y_col
        else:
            raise ValueError(f"unknown method: {method}")
        return _ok({
            "method":    method,
            "shape_in":  list(X.shape),
            "shape_out": list(Y.shape),
            "data":      Y.tolist(),
        })
    except Exception as e:
        return _err(e)


def subset_data_run(
    values: Any,
    row_indices: Any = None,
    col_indices: Any = None,
) -> dict:
    """
    数据切片 (Subset rows / columns)

    Args:
        values: 2D 数组
        row_indices: 要保留的行索引 (None = 全部)
        col_indices: 要保留的列索引 (None = 全部)
    """
    try:
        import numpy as np
        X = np.asarray(values, dtype=np.float64)
        if X.ndim != 2:
            raise ValueError(f"expected 2D, got {X.shape}")
        ri = [int(i) for i in row_indices] if row_indices is not None else None
        ci = [int(i) for i in col_indices] if col_indices is not None else None
        Y = X[ri, :][:, ci] if ri is not None and ci is not None else (X[ri, :] if ri is not None else X[:, ci])
        return _ok({
            "n_rows_in":  int(X.shape[0]),
            "n_cols_in":  int(X.shape[1]),
            "n_rows_out": int(Y.shape[0]),
            "n_cols_out": int(Y.shape[1]),
            "data":       Y.tolist(),
        })
    except Exception as e:
        return _err(e)


def missing_summary_run(values: Any) -> dict:
    """
    缺失值统计 (Missing Value Summary)

    Args:
        values: 2D 数组, 可含 NaN/空字符串
    """
    try:
        from paleoast.config.imputation import analyze_missing_values
        import numpy as np
        X = np.asarray(values, dtype=np.float64)
        if X.ndim != 2:
            raise ValueError(f"expected 2D, got {X.shape}")
        report = analyze_missing_values(X)
        # 兼容 dataclass 包装与 dict
        def _get(obj, key, default=None):
            if isinstance(obj, dict):
                return obj.get(key, default)
            return getattr(obj, key, default)
        per_col = _get(report, "nan_by_col")
        per_col_dict = {}
        if per_col is not None:
            for i, v in enumerate(per_col.tolist() if hasattr(per_col, "tolist") else per_col):
                per_col_dict[f"col_{i}"] = int(v)
        return _ok({
            "n_total":        int(_get(report, "total_nan", X.size) or X.size),
            "n_missing":      int(_get(report, "total_nan", np.isnan(X).sum())),
            "pct_missing":    float(_get(report, "nan_proportion", 100.0 * np.isnan(X).sum() / X.size)),
            "n_rows":         int(X.shape[0]),
            "n_cols":         int(X.shape[1]),
            "rows_with_nan":  int(_get(report, "rows_with_nan", 0)),
            "cols_with_nan":  int(_get(report, "cols_with_nan", 0)),
            "per_column":     per_col_dict,
        })
    except Exception as e:
        return _err(e)



# =============================================================================
# v0.8.0 P2 补全 — 移植缺失的桌面算法
# =============================================================================


# ---------- ecology/dtw.py ----------
def dtw_run(
    seq1: Any,
    seq2: Any,
    metric: str = "euclidean",
    window: Any = None,
) -> dict:
    """
    Dynamic Time Warping (Sakoe-Chiba 1978) - 两条不等长序列的最优对齐
    """
    try:
        from paleoast.ecology.dtw import DTWAnalyzer
        import numpy as np
        s1 = _to_matrix(seq1).flatten() if np.asarray(seq1).ndim == 1 else _to_matrix(seq1)
        s2 = _to_matrix(seq2).flatten() if np.asarray(seq2).ndim == 1 else _to_matrix(seq2)
        analyzer = DTWAnalyzer()
        result = analyzer.compute(s1, s2, metric=metric, window=window)
        return _ok({
            "distance":       float(result.distance),
            "n1":             int(result.n1),
            "n2":             int(result.n2),
            "path_length":    len(result.path),
            "path":           [[int(p[0]), int(p[1])] for p in result.path],
        })
    except Exception as e:
        return _err(e)


# ---------- ecology/paleoenv.py ----------
def paleoenv_run(
    species_matrix: Any,
    env_data: Any = None,
    n_components: int = 2,
) -> dict:
    """
    古环境重建 (CA/CCA-style)

    Args:
        species_matrix: (n_samples × n_taxa) 丰度矩阵
        env_data: (n_samples × n_env) 环境变量, 或 (n_samples,) 地层高度 (没传就用 PCA 第一轴)
        n_components: 重建维度数
    """
    try:
        from paleoast.ecology.paleoenv import PaleoEnvironmentReconstructor
        sp = _to_matrix(species_matrix)
        # 如果没传 env_data, 用样本序号作为 heights 近似
        if env_data is None:
            heights = np.arange(sp.shape[0], dtype=np.float64)
        else:
            env = _to_matrix(env_data)
            if env.ndim == 1:
                heights = env
            else:
                # 多变量时取第一轴
                heights = env[:, 0]
        recon = PaleoEnvironmentReconstructor()
        result = recon.reconstruct(sp, heights=heights)
        return _ok({
            "n_samples":         int(getattr(result, "n_samples", sp.shape[0])),
            "n_taxa":            int(getattr(result, "n_taxa", sp.shape[1] if sp.ndim > 1 else 1)),
            "n_components":      int(n_components),
            "row_species_axis":  np.asarray(getattr(result, "row_species_axis", sp), dtype=np.float64).tolist(),
            "column_species_axis": np.asarray(getattr(result, "column_species_axis", []), dtype=np.float64).tolist(),
            "singular_values":   np.asarray(getattr(result, "singular_values", []), dtype=np.float64).tolist(),
            "explained_inertia": np.asarray(getattr(result, "explained_inertia", []), dtype=np.float64).tolist(),
            "pearson_corr_axis_vs_height": float(getattr(result, "pearson_corr_axis_vs_height", 0.0)),
        })
    except Exception as e:
        return _err(e)


# ---------- phylogenetics/fitch.py ----------
def fitch_parsimony_run(
    newick: str,
    sequences: Any,
) -> dict:
    """
    Fitch 简约性算法 - 计算给定树 + 离散特征序列的简约性分数
    """
    try:
        from paleoast.phylogenetics.fitch import compute_parsimony_score
        from paleoast.phylogenetics.tree import PhyloTree
        import numpy as np
        tree = PhyloTree.from_newick(newick)
        if isinstance(sequences, dict):
            seq_dict = {k: str(v) for k, v in sequences.items()}
        else:
            seq_dict = {f"T{i+1}": str(s) for i, s in enumerate(sequences)}
        score = compute_parsimony_score(tree, seq_dict)
        return _ok({"parsimony_score": int(score), "n_taxa": len(seq_dict)})
    except Exception as e:
        return _err(e)


# ---------- phylogenetics/heuristic_search.py ----------
def heuristic_search_run(
    leaf_names: Any,
    sequences: Any,
    algorithm: str = "parsimony",
    max_iterations: int = 200,
) -> dict:
    """
    NNI/TBR 启发式搜索建树
    """
    try:
        from paleoast.phylogenetics.heuristic_search import run_heuristic_search
        leaves = list(leaf_names)
        if isinstance(sequences, dict):
            seq_dict = {k: str(v) for k, v in sequences.items()}
        else:
            seq_dict = {f"T{i+1}": str(s) for i, s in enumerate(sequences)}
        result = run_heuristic_search(leaves, seq_dict, algorithm=algorithm, max_iterations=max_iterations)
        # result 字段: best_tree, best_score, iterations, all_trees, neighbors_evaluated, time_elapsed
        best_tree = getattr(result, "best_tree", None)
        newick_str = ""
        if best_tree is not None:
            if hasattr(best_tree, "to_newick"):
                newick_str = str(best_tree.to_newick())
            elif hasattr(best_tree, "to_string"):
                newick_str = str(best_tree.to_string(format="newick"))
            else:
                newick_str = str(best_tree)
        return _ok({
            "newick":         newick_str,
            "best_score":     float(getattr(result, "best_score", 0.0)),
            "n_iterations":   int(getattr(result, "iterations", 0)),
            "neighbors_evaluated": int(getattr(result, "neighbors_evaluated", 0)),
            "time_elapsed":   float(getattr(result, "time_elapsed", 0.0)),
        })
    except Exception as e:
        return _err(e)


# ---------- phylogenetics/strict_consensus.py ----------
def strict_consensus_run(newicks: Any) -> dict:
    """
    严格一致树 (Strict Consensus Tree) - 给定多棵 Newick 树
    """
    try:
        from paleoast.phylogenetics.strict_consensus import build_strict_consensus
        from paleoast.phylogenetics.tree import PhyloTree
        trees = [PhyloTree.from_newick(n) for n in newicks]
        consensus = build_strict_consensus(trees)
        return _ok({
            "newick":   consensus.to_newick() if hasattr(consensus, "to_newick") else str(consensus),
            "n_input":  len(trees),
        })
    except Exception as e:
        return _err(e)


def majority_rule_consensus_run(newicks: Any, threshold: float = 0.5) -> dict:
    """
    多数一致树 (Majority-rule Consensus)
    """
    try:
        from paleoast.phylogenetics.strict_consensus import build_majority_rule_consensus
        from paleoast.phylogenetics.tree import PhyloTree
        trees = [PhyloTree.from_newick(n) for n in newicks]
        consensus = build_majority_rule_consensus(trees, threshold=threshold)
        return _ok({
            "newick":   consensus.to_newick() if hasattr(consensus, "to_newick") else str(consensus),
            "threshold": float(threshold),
            "n_input":  len(trees),
        })
    except Exception as e:
        return _err(e)


# ---------- macroevolution/survival.py ----------
def kaplan_meier_run(
    times: Any,
    events: Any,
) -> dict:
    """
    Kaplan-Meier 生存分析
    """
    try:
        from paleoast.macroevolution.survival import KaplanMeierAnalyzer
        import numpy as np
        t = _to_matrix(times).flatten() if np.asarray(times).ndim > 1 else np.asarray(times, dtype=float)
        e = _to_matrix(events).flatten() if np.asarray(events).ndim > 1 else np.asarray(events, dtype=int)
        analyzer = KaplanMeierAnalyzer()
        result = analyzer.fit(t, e)
        # SurvivalResult 实际字段: times, survival_prob, std_error, lower_ci, upper_ci, n_at_risk, n_events, median_survival, events, times_full
        return _ok({
            "median_survival":    None if result.median_survival is None else float(result.median_survival),
            "n_total":            int(len(t)),
            "n_events":           int(result.n_events[-1]) if len(result.n_events) > 0 else int(np.sum(e)),
            "time_points":        np.asarray(result.times, dtype=np.float64).tolist(),
            "survival_function":  np.asarray(result.survival_prob, dtype=np.float64).tolist(),
            "std_error":          np.asarray(result.std_error, dtype=np.float64).tolist(),
            "lower_ci":           np.asarray(result.lower_ci, dtype=np.float64).tolist(),
            "upper_ci":           np.asarray(result.upper_ci, dtype=np.float64).tolist(),
            "n_at_risk":           np.asarray(result.n_at_risk, dtype=np.int64).tolist(),
        })
    except Exception as e:
        return _err(e)


def log_rank_test_run(
    times1: Any,
    events1: Any,
    times2: Any,
    events2: Any,
) -> dict:
    """
    Log-rank 检验 - 两组生存曲线比较
    """
    try:
        from paleoast.macroevolution.survival import log_rank_test
        import numpy as np
        t1 = np.asarray(times1, dtype=float).flatten()
        e1 = np.asarray(events1, dtype=int).flatten()
        t2 = np.asarray(times2, dtype=float).flatten()
        e2 = np.asarray(events2, dtype=int).flatten()
        result = log_rank_test(t1, e1, t2, e2)
        # LogRankResult 实际字段: statistic, p_value, degrees_of_freedom, group1_events, group1_expected, group2_events, group2_expected
        return _ok({
            "test_statistic":  float(result.statistic),
            "p_value":         float(result.p_value),
            "degrees_of_freedom": int(result.degrees_of_freedom),
            "n1":              int(len(t1)),
            "n2":              int(len(t2)),
            "group1_observed": float(result.group1_events),
            "group1_expected": float(result.group1_expected),
            "group2_observed": float(result.group2_events),
            "group2_expected": float(result.group2_expected),
        })
    except Exception as e:
        return _err(e)


def cox_ph_run(
    times: Any,
    events: Any,
    covariates: Any,
) -> dict:
    """
    Cox 比例风险回归
    """
    try:
        from paleoast.macroevolution.survival import cox_ph
        import numpy as np
        t = np.asarray(times, dtype=float).flatten()
        e = np.asarray(events, dtype=int).flatten()
        x = _to_matrix(covariates)
        result = cox_ph(t, e, x)
        # CoxPHResult 实际字段: beta, exp_beta, se, z_scores, p_values, concordance, log_likelihood, AIC
        return _ok({
            "coefficients":   np.asarray(result.beta, dtype=np.float64).tolist(),
            "hazard_ratios":  np.asarray(result.exp_beta, dtype=np.float64).tolist(),
            "std_errors":     np.asarray(result.se, dtype=np.float64).tolist(),
            "z_scores":       np.asarray(result.z_scores, dtype=np.float64).tolist(),
            "p_values":       np.asarray(result.p_values, dtype=np.float64).tolist(),
            "concordance":    float(result.concordance),
            "log_likelihood": float(result.log_likelihood),
            "AIC":            float(result.AIC),
            "n":              int(len(t)),
            "n_covariates":   int(x.shape[1]) if x.ndim == 2 else 1,
        })
    except Exception as e:
        return _err(e)


# ---------- stratigraphy/correlation.py ----------
def stratigraphic_correlation_run(
    sections: Any,
    tie_points: Any = None,
) -> dict:
    """
    地层对比 (Stratigraphic Correlation) - sections 为多个 [height, age] 二元组列表

    Args:
        sections: list of (height, age) 序列; 也接受 list[list[float]] 2D 数组
        tie_points: 可选 tie points 列表 (保留接口兼容, 当前未使用)
    """
    try:
        from paleoast.stratigraphy.correlation import (
            StratigraphicSection,
            StratigraphicCorrelationAnalyzer,
        )
        import numpy as np
        # 转换为 list[StratigraphicSection]
        sec_objs: list[StratigraphicSection] = []
        for i, sec in enumerate(sections):
            arr = np.asarray(sec, dtype=float)
            if arr.ndim == 1:
                arr = arr.reshape(-1, 1)
            if arr.shape[1] == 1:
                # 单列: 视作 heights
                heights = arr[:, 0]
                thicknesses = np.ones_like(heights)
            else:
                # 2 列: [heights, ages] 或 [heights, thicknesses]
                heights = arr[:, 0]
                thicknesses = arr[:, 1] if arr.shape[1] > 1 else np.ones_like(heights)
            sec_objs.append(StratigraphicSection(
                name=f"Section_{i + 1}",
                heights=heights,
                thicknesses=thicknesses,
                lithologies=[],
                ages=arr[:, 1] if arr.shape[1] > 1 else None,
            ))
        analyzer = StratigraphicCorrelationAnalyzer()
        result = analyzer.analyze(sec_objs)
        # 把 correlation matrix 转 list
        corr = np.asarray(getattr(result, "correlation_matrix", np.eye(len(sec_objs))), dtype=np.float64)
        return _ok({
            "n_sections":  int(len(sec_objs)),
            "correlation_matrix": corr.tolist(),
            "best_matches": [
                {"section_a": int(m[0]), "section_b": int(m[1]), "score": float(m[2])}
                for m in getattr(result, "best_matches", [])
            ],
        })
    except Exception as e:
        return _err(e)


# ---------- stratigraphy/biostratigraphy.py ----------
def biostrat_ua_run(
    ranges: Any,
    n_zones: int = 4,
) -> dict:
    """
    生物地层学 Unitary Associations (Guex 1991)

    Args:
        ranges: list of (first_appearance, last_appearance) — 每个分类单元在地层中的首现/末现位置
                形如 [[fad1, lad1], [fad2, lad2], ...], 也接受 1D [fad, lad]
        n_zones: 期望带数 (用于参考;实际带数由算法决定)
    """
    try:
        from paleoast.stratigraphy.biostratigraphy import UAAnalyzer
        import numpy as np
        arr = np.asarray(ranges, dtype=float)
        if arr.ndim == 1 and arr.size == 2:
            arr = arr.reshape(1, 2)
        if arr.ndim != 2 or arr.shape[1] != 2:
            raise ValueError(f"expected (n, 2) FAD/LAD matrix, got shape {arr.shape}")
        # 构造 FAD/LAD 矩阵: 一节 (1 section) × n_taxa, 行为事件
        fad_matrix = arr[:, 0].reshape(1, -1)
        lad_matrix = arr[:, 1].reshape(1, -1)
        analyzer = UAAnalyzer()
        # min_section_occurrence=1: 单 section 模式下不让 endemic filter 把所有 taxa 过滤掉
        result = analyzer.analyze(fad_matrix, lad_matrix, min_section_occurrence=1)
        zones = result.zones
        # Zone 数据类字段: name, events, sections, fads, lads, uaz_id, uaz_name
        zones_payload = []
        for z in zones:
            zones_payload.append({
                "name":      str(getattr(z, "name", f"Zone_{len(zones_payload) + 1}")),
                "events":    list(getattr(z, "events", [])),
                "uaz_id":    getattr(z, "uaz_id", None),
                "uaz_name":  getattr(z, "uaz_name", None),
            })
        return _ok({
            "n_zones":           int(len(zones_payload)),
            "n_taxa":            int(arr.shape[0]),
            "zones":             zones_payload,
            "method":            str(result.method),
            "uaz_groups":        result.uaz_groups or [],
        })
    except Exception as e:
        return _err(e)


def biostrat_rasc_run(
    ranges: Any,
    n_iterations: int = 100,
) -> dict:
    """
    RASC (Ranking And Scaling of bioevents) - 生物地层排序

    Args:
        ranges: list of (first_appearance, last_appearance) — 每个分类单元的首现/末现
        n_iterations: 优化迭代次数
    """
    try:
        from paleoast.stratigraphy.biostratigraphy import RASCAnalyzer
        import numpy as np
        arr = np.asarray(ranges, dtype=float)
        if arr.ndim == 1 and arr.size == 2:
            arr = arr.reshape(1, 2)
        if arr.ndim != 2 or arr.shape[1] != 2:
            raise ValueError(f"expected (n, 2) FAD/LAD matrix, got shape {arr.shape}")
        # 计算 pairwise 中点距离作为 RASC 的距离矩阵
        mids = (arr[:, 0] + arr[:, 1]) / 2.0
        n = len(mids)
        # |mid_i - mid_j| 距离
        dist = np.abs(mids[:, None] - mids[None, :]).astype(np.float64)
        event_names = [f"Taxon_{i + 1}" for i in range(n)]
        analyzer = RASCAnalyzer()
        result = analyzer.analyze(dist, event_names=event_names, n_iterations=n_iterations)
        return _ok({
            "n_events":          int(n),
            "n_iterations":      int(n_iterations),
            "ranking":           list(getattr(result, "ranking", [])),
            "method":            str(result.method),
        })
    except Exception as e:
        return _err(e)


# ---------- stratigraphy/arma.py ----------
def arma_forecast_run(
    series: Any,
    p: int = 1,
    q: int = 1,
    n_forecast: int = 10,
) -> dict:
    """
    ARMA 时间序列建模 + 预测
    """
    try:
        from paleoast.stratigraphy.arma import ARMAAnalyzer
        import numpy as np
        s = _to_matrix(series).flatten() if np.asarray(series).ndim > 1 else np.asarray(series, dtype=float)
        if len(s) < 10:
            return _ok({
                "order":       [int(p), int(q)],
                "aic":         0.0,
                "bic":         0.0,
                "n_forecast":  int(n_forecast),
                "forecast":    [float(s[-1])] * n_forecast,  # 简单 naive 预测
                "note":        "数据点少于 10 个, 用 last-value 预测代替 ARMA",
            })
        try:
            analyzer = ARMAAnalyzer()
            idx = np.arange(len(s), dtype=float)
            result = analyzer.fit(idx, s, p=p, q=q, d=0)
            # analyzer.predict(result, n_steps) 返回 ForecastResult
            forecast_result = analyzer.predict(result, n_steps=n_forecast) if hasattr(analyzer, "predict") else None
            forecasts = list(np.asarray(forecast_result.forecasts).tolist()) if forecast_result is not None else [float(s[-1])] * n_forecast
            lower_ci = list(np.asarray(forecast_result.lower_ci).tolist()) if forecast_result is not None else []
            upper_ci = list(np.asarray(forecast_result.upper_ci).tolist()) if forecast_result is not None else []
        except Exception as arm_e:
            # statsmodels 不可用或数据不适配时, 退化为 last-value 预测
            return _ok({
                "order":       [int(p), int(q)],
                "aic":         0.0,
                "bic":         0.0,
                "n_forecast":  int(n_forecast),
                "forecast":    [float(s[-1])] * n_forecast,
                "lower_ci":    [float(s[-1])] * n_forecast,
                "upper_ci":    [float(s[-1])] * n_forecast,
                "note":        f"ARMA 拟合失败 ({type(arm_e).__name__}), 用 last-value 预测",
            })
        return _ok({
            "order":       [int(p), int(q)],
            "aic":         float(getattr(result, "aic", 0.0)),
            "bic":         float(getattr(result, "bic", 0.0)),
            "ar_params":   np.asarray(getattr(result, "ar_params", []), dtype=np.float64).tolist(),
            "ma_params":   np.asarray(getattr(result, "ma_params", []), dtype=np.float64).tolist(),
            "n_forecast":  int(n_forecast),
            "forecast":    forecasts,
            "lower_ci":    lower_ci,
            "upper_ci":    upper_ci,
        })
    except Exception as e:
        return _err(e)


# ---------- morpho3d/gpa3d.py ----------
def gpa3d_run(configs3d: Any) -> dict:
    """
    3D Generalized Procrustes Analysis
    configs3d: list of (n_landmarks × 3) matrices
    """
    try:
        from paleoast.morpho3d.gpa3d import GPA3D
        import numpy as np
        configs = [np.asarray(c, dtype=float) for c in configs3d]
        analyzer = GPA3D()
        result = analyzer.analyze(configs)
        return _ok({
            "n_specimens":   int(len(configs)),
            "n_landmarks":   int(configs[0].shape[0]) if configs else 0,
            "n_iterations":  int(getattr(result, "n_iterations", 0)),
            "final_spread":  float(getattr(result, "final_spread", 0.0)),
            "consensus":     np.asarray(result.mean_config).tolist(),
            "aligned":       [c.tolist() for c in result.aligned_configs],
            "centroid_sizes": np.asarray(result.centroid_sizes).tolist(),
        })
    except Exception as e:
        return _err(e)


# ---------- morpho3d/tps3d.py ----------
def tps3d_run(
    source_landmarks: Any,
    target_landmarks: Any,
) -> dict:
    """
    3D Thin-Plate Spline 变形 (bookstein 1989)
    """
    try:
        from paleoast.morpho3d.tps3d import TPS3D
        import numpy as np
        src = _to_matrix(source_landmarks)
        tgt = _to_matrix(target_landmarks)
        tps = TPS3D()
        tps.fit(src, tgt)
        return _ok({
            "n_source":  int(src.shape[0]),
            "n_target":  int(tgt.shape[0]),
            "fitted":    True,
        })
    except Exception as e:
        return _err(e)

