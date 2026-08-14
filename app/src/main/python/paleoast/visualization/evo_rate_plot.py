"""Evolution Rate 可视化 (Android 端 stub)"""
from __future__ import annotations
import logging
from typing import Any
logger = logging.getLogger(__name__)


class EvolutionRatePlotter:
    def __init__(self, style: str = "default") -> None:
        self._style = style
        logger.debug("EvolutionRatePlotter stub initialized (no-op on Android)")

    def plot_phenogram(self, *a: Any, **kw: Any): return None
    def plot_model_comparison(self, *a: Any, **kw: Any): return None
