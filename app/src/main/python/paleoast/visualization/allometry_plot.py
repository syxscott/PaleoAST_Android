"""Allometry 可视化 (Android 端 stub)"""
from __future__ import annotations
import logging
from typing import Any
logger = logging.getLogger(__name__)


class AllometryPlotter:
    def __init__(self, style: str = "default") -> None:
        self._style = style
        logger.debug("AllometryPlotter stub initialized (no-op on Android)")

    def plot_allometry_scatter(self, *a: Any, **kw: Any): return None
    def plot_regression(self, *a: Any, **kw: Any): return None
