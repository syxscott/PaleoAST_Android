"""
Dynamic Time Warping (DTW) — v0.8.0 移植自 desktop PaleoAST
Sakoe & Chiba 1978
"""
import logging
import threading
from dataclasses import dataclass
import numpy as np
import numpy.typing as npt
from scipy.spatial.distance import cdist

logger = logging.getLogger(__name__)


class ComputationError(Exception):
    """In-file substitute for utils.exceptions.ComputationError."""


def validate_data_array(
    arr, allow_nan: bool = False, name: str = "data"
) -> np.ndarray:
    """In-file substitute for utils.validators.validate_data_array."""
    out = np.asarray(arr, dtype=np.float64)
    if not allow_nan and np.any(np.isnan(out)):
        raise ComputationError(f"{name} contains NaN")
    if np.any(np.isinf(out)):
        raise ComputationError(f"{name} contains Inf")
    return out


@dataclass
class DTWResult:
    distance: float
    path: list
    warped_seq1: np.ndarray
    warped_seq2: np.ndarray
    cumulative_matrix: np.ndarray
    n1: int
    n2: int

    def summary(self) -> str:
        return (
            "Dynamic Time Warping (DTW) Results\n"
            "=" * 50 + "\n"
            f"Sequence lengths: {self.n1}, {self.n2}\n"
            f"DTW distance: {self.distance:.4f}\n"
            f"Path length: {len(self.path)}"
        )


class DTWAnalyzer:
    def __init__(self):
        self._logger = logging.getLogger("paleoast.dtw.DTWAnalyzer")
        self._lock = threading.RLock()
        self._last_result = None

    def compute(
        self,
        seq1,
        seq2,
        metric: str = "euclidean",
        window=None,
    ) -> DTWResult:
        with self._lock:
            s1 = validate_data_array(seq1, allow_nan=False, name="seq1")
            s2 = validate_data_array(seq2, allow_nan=False, name="seq2")
            if s1.ndim == 1:
                s1 = s1.reshape(-1, 1)
            if s2.ndim == 1:
                s2 = s2.reshape(-1, 1)
            n1 = s1.shape[0]
            n2 = s2.shape[0]
            self._logger.info(f"Computing DTW: seq1({n1}) seq2({n2}) metric={metric} window={window}")
            dist_mat = cdist(s1, s2, metric=metric)
            cum_dist = np.full((n1, n2), np.inf)
            cum_dist[0, 0] = dist_mat[0, 0]
            for i in range(1, n1):
                if window is None or i <= window:
                    cum_dist[i, 0] = cum_dist[i - 1, 0] + dist_mat[i, 0]
            for j in range(1, n2):
                if window is None or j <= window:
                    cum_dist[0, j] = cum_dist[0, j - 1] + dist_mat[0, j]
            for i in range(1, n1):
                for j in range(1, n2):
                    if window is not None and abs(i - j) > window:
                        continue
                    cum_dist[i, j] = dist_mat[i, j] + min(
                        cum_dist[i - 1, j],
                        cum_dist[i, j - 1],
                        cum_dist[i - 1, j - 1],
                    )
            if not np.isfinite(cum_dist[n1 - 1, n2 - 1]):
                raise ComputationError(
                    f"DTW: no valid path under window={window} for n1={n1} n2={n2}"
                )
            path = []
            i, j = n1 - 1, n2 - 1
            path.append((i, j))
            while i > 0 or j > 0:
                if i == 0:
                    j -= 1
                elif j == 0:
                    i -= 1
                else:
                    candidates = [
                        (cum_dist[i - 1, j - 1], i - 1, j - 1),
                        (cum_dist[i - 1, j], i - 1, j),
                        (cum_dist[i, j - 1], i, j - 1),
                    ]
                    finite_candidates = [c for c in candidates if np.isfinite(c[0])]
                    if not finite_candidates:
                        break
                    _, i, j = min(finite_candidates, key=lambda x: x[0])
                path.append((i, j))
            path.reverse()
            warped_seq1 = s1[[p[0] for p in path]]
            warped_seq2 = s2[[p[1] for p in path]]
            dtw_distance = cum_dist[n1 - 1, n2 - 1]
            result = DTWResult(
                distance=float(dtw_distance),
                path=path,
                warped_seq1=warped_seq1,
                warped_seq2=warped_seq2,
                cumulative_matrix=cum_dist,
                n1=n1,
                n2=n2,
            )
            self._last_result = result
            return result

    def distance_matrix(self, sequences, metric: str = "euclidean", window=None):
        n = len(sequences)
        if n == 0:
            return np.array([]), []
        dist_mat = np.zeros((n, n))
        warped = [None] * n
        warped[0] = np.asarray(sequences[0])
        for i in range(n):
            for j in range(i + 1, n):
                result = self.compute(sequences[i], sequences[j], metric, window)
                dist_mat[i, j] = result.distance
                dist_mat[j, i] = result.distance
                if i == 0:
                    warped[j] = result.warped_seq2
                    warped[0] = result.warped_seq1
        for k in range(n):
            if warped[k] is None:
                warped[k] = np.asarray(sequences[k])
        return dist_mat, [np.asarray(w) for w in warped]

    def lb_keogh(self, query, reference, window: int = 5) -> float:
        if query.ndim > 1:
            query = query.reshape(-1)
        if reference.ndim > 1:
            reference = reference.reshape(-1)
        n_q = len(query)
        n_r = len(reference)
        U = np.full(n_r, np.inf)
        L = np.full(n_r, -np.inf)
        for j in range(n_r):
            lower = max(0, j - window)
            upper = min(n_r - 1, j + window)
            U[j] = np.max(reference[lower:upper + 1])
            L[j] = np.min(reference[lower:upper + 1])
        lb = 0.0
        for i in range(n_q):
            j = min(i, n_r - 1)
            if query[i] > U[j]:
                lb += (query[i] - U[j]) ** 2
            elif query[i] < L[j]:
                lb += (L[j] - query[i]) ** 2
        return float(np.sqrt(lb))

    @property
    def last_result(self):
        with self._lock:
            return self._last_result
