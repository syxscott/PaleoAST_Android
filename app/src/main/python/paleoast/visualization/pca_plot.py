"""
PCA 可视化 (Android 端 stub)

桌面端使用 matplotlib 渲染. Android 端:
  - 算法层 (pca.py) 仍能算出 scores / loadings / explained_variance
  - 渲染由 Compose 端用 PlotPalette 自己绘制

此模块仅占位, 不 import matplotlib. 任何调用方应改用 Compose 图表.
"""

from __future__ import annotations

import logging
from typing import Any

logger = logging.getLogger(__name__)


class PCAPlotter:
    """Stub: Android 端不绘制, 返回 None 让 UI 端用 Compose 重画"""

    def __init__(self, style: str = "default") -> None:
        self._style = style
        logger.debug("PCAPlotter stub initialized (no-op on Android)")

    def plot_scores(self, *args: Any, **kwargs: Any): return None
    def plot_loadings(self, *args: Any, **kwargs: Any): return None
    def plot_biplot(self, *args: Any, **kwargs: Any): return None
    def plot_scree(self, *args: Any, **kwargs: Any): return None
