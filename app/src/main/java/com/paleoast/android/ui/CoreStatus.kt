package com.paleoast.android.ui

import com.paleoast.android.bridge.PaleoPython
import com.paleoast.android.bridge.TOTAL_PALEOAST_APIS

/**
 * v0.9.0+ (Phase 1): CoreStatus — 静态算法核心状态, 取代原来从 Python kernel 拉的 KernelInfo
 *
 * 用法:
 *  - HomeScreen HeroCard 显示 runtime / mathBackend / 进度
 *  - SettingsScreen 设置页显示完整 4 项
 *  - implementedCount 从 PaleoPython.implemented.size 动态读取, 加算法时自动更新
 */
data class CoreStatus(
    val version: String = "0.9.0-kotlin-core",
    val runtime: String = "Kotlin 2.0.21",
    val mathBackend: String = "Apache Commons Math 3.6.1",
    val implementedCount: Int = countImplemented(),
    val totalCount: Int = TOTAL_PALEOAST_APIS,
) {
    val progressLabel: String get() = "$implementedCount/$totalCount 已实装"

    companion object {
        // 没法直接读 PaleoPython.implemented (private), 走 ping/kernelInfo 间接拿
        private fun countImplemented(): Int {
            val info = PaleoPython.kernelInfo()
            @Suppress("UNCHECKED_CAST")
            val list = (info["implementedApis"] as? List<String>) ?: emptyList()
            return list.size
        }
    }
}

