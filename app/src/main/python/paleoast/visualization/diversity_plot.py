"""Diversity 可视化 (Android 端 stub)"""
from __future__ import annotations
import logging
from typing import Any
logger = logging.getLogger(__name__)


class DiversityPlotter:
    def __init__(self, style: str = "default") -> None:
        self._style = style
        logger.debug("DiversityPlotter stub initialized (no-op on Android)")

    def plot_rareaction(self, *a: Any, **kw: Any): return None
    def plot_diversity_indices(self, *a: Any, **kw: Any): return None
