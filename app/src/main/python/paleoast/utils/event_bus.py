# =============================================================================
# FILE: utils/event_bus.py
# =============================================================================
"""
Event Bus for PaleoAST (Android 端无 PyQt6 实现)

原桌面版使用 PyQt6 signal/slot, Android 端改用 Python threading
实现同步事件总线。语义保持兼容:
    - data_changed, metadata_changed, undo_stack_changed
    - analysis_started, analysis_completed, analysis_failed
    - visualization_updated, plot_settings_changed

API 兼容 (emit_* 方法), Android 端不再订阅这些事件, 仅为兼容
state_manager 等老代码存在。
"""

from __future__ import annotations

import logging
import threading
from collections import defaultdict
from typing import Any, Callable

logger = logging.getLogger(__name__)


class EventBus:
    """
    线程安全的同步事件总线 (无 Qt 依赖)
    """

    _instance: "EventBus | None" = None
    _instance_lock = threading.Lock()

    def __new__(cls) -> "EventBus":
        if cls._instance is None:
            with cls._instance_lock:
                if cls._instance is None:
                    cls._instance = super().__new__(cls)
                    cls._instance._initialized = False
        return cls._instance

    def __init__(self) -> None:
        if self._initialized:
            return
        self._lock = threading.RLock()
        self._subscribers: dict[str, list[Callable]] = defaultdict(list)
        self._initialized = True
        self._logger = logging.getLogger(f"{__name__}.EventBus")
        self._logger.info("EventBus (headless) initialized")

    @classmethod
    def get_instance(cls) -> "EventBus":
        return cls()

    @classmethod
    def reset_instance(cls) -> None:
        with cls._instance_lock:
            cls._instance = None

    # ---- subscribe -----------------------------------------------------------

    def on(self, event: str, handler: Callable) -> Callable:
        """订阅事件, 返回 handler 便于取消订阅"""
        with self._lock:
            self._subscribers[event].append(handler)
        return handler

    def off(self, event: str, handler: Callable) -> None:
        with self._lock:
            if handler in self._subscribers.get(event, []):
                self._subscribers[event].remove(handler)

    # ---- publish -------------------------------------------------------------

    def _publish(self, event: str, *args: Any) -> None:
        with self._lock:
            handlers = list(self._subscribers.get(event, []))
        for h in handlers:
            try:
                h(*args)
            except Exception:
                self._logger.exception("EventBus handler error for %s", event)

    # ---- Data Events ---------------------------------------------------------

    def emit_data_changed(self, matrix: Any) -> None:
        self._logger.debug("Event: data_changed")
        self._publish("data_changed", matrix)

    def emit_metadata_changed(self, scope: str, index: int, metadata: dict[str, Any]) -> None:
        self._logger.debug(f"Event: metadata_changed scope={scope} index={index}")
        self._publish("metadata_changed", scope, index, metadata)

    def emit_undo_stack_changed(self) -> None:
        self._publish("undo_stack_changed")

    # ---- Analysis Events -----------------------------------------------------

    def emit_analysis_started(self, analysis_name: str) -> None:
        self._logger.debug(f"Event: analysis_started {analysis_name}")
        self._publish("analysis_started", analysis_name)

    def emit_analysis_completed(self, analysis_name: str, result: Any) -> None:
        self._logger.debug(f"Event: analysis_completed {analysis_name}")
        self._publish("analysis_completed", analysis_name, result)

    def emit_analysis_failed(self, analysis_name: str, error: str) -> None:
        self._logger.warning(f"Event: analysis_failed {analysis_name}: {error}")
        self._publish("analysis_failed", analysis_name, error)

    # ---- Visualization Events ------------------------------------------------

    def emit_visualization_updated(self, plot_id: str) -> None:
        self._publish("visualization_updated", plot_id)

    def emit_plot_settings_changed(self, settings: dict[str, Any]) -> None:
        self._publish("plot_settings_changed", settings)


def get_event_bus() -> EventBus:
    """获取 EventBus 单例"""
    return EventBus()
