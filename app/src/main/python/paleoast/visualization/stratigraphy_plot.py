"""Stratigraphy 可视化 (Android 端 stub)"""
from __future__ import annotations
import logging
from typing import Any
logger = logging.getLogger(__name__)


class StratigraphyPlotter:
    def __init__(self, style: str = "default") -> None:
        self._style = style
        logger.debug("StratigraphyPlotter stub initialized (no-op on Android)")

    def plot_extinction_ranges(self, *a: Any, **kw: Any): return None
    def plot_coniss(self, *a: Any, **kw: Any): return None
    def plot_correlation(self, *a: Any, **kw: Any): return None
    def plot_dtw_warping(self, *a: Any, **kw: Any): return None
