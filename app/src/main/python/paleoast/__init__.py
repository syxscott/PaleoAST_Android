"""
PaleoAST Python 算法内核 (Android 端嵌入)

调用约定:
    from paleoast.paleoast_api import pca_run, diversity_compute, ...
    from paleoast.statistics.pca import PCAAnalyzer  # 高级 API

注意: 整个包不会 import PyQt6 / matplotlib, 可在 Chaquopy 嵌入式 Python 中安全运行.
"""

__version__ = "0.1.0"
