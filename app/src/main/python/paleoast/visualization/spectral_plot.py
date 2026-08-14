"""Spectral 可视化 (Android 端 stub)"""
from __future__ import annotations
import logging
from typing import Any
logger = logging.getLogger(__name__)


class SpectralPlotter:
    def __init__(self, style: str = "default") -> None:
        self._style = style
        logger.debug("SpectralPlotter stub initialized (no-op on Android)")

    def plot_periodogram(self, *a: Any, **kw: Any): return None
    def plot_spectrum(self, *a: Any, **kw: Any): return None
