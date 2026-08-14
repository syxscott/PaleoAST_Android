"""
PaleoAST Visualization Package (Android 端 stub)

桌面端使用 matplotlib 渲染所有图表. Android 端:
  - 此 package 全部为 stub, 不 import matplotlib
  - 算法层返回 dataclass 结果, 由 Compose UI 自己渲染

各 plotter 类签名与原版兼容, 调用不报错, 仅返回 None.
"""

from .allometry_plot import AllometryPlotter
from .diversity_plot import DiversityPlotter
from .evo_rate_plot import EvolutionRatePlotter
from .pca_plot import PCAPlotter
from .spectral_plot import SpectralPlotter
from .stratigraphy_plot import StratigraphyPlotter

__all__ = [
    "AllometryPlotter",
    "DiversityPlotter",
    "EvolutionRatePlotter",
    "PCAPlotter",
    "SpectralPlotter",
    "StratigraphyPlotter",
]
