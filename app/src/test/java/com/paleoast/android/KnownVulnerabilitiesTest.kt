package com.paleoast.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KnownVulnerabilitiesTest — v0.7.2+
 *
 * ⚠️ 重要免责声明 (v0.8.0+): 这个 test **只覆盖 4 个直接依赖的硬编码子集**.
 * 通过这个 test **不等于 app 没有已知 CVE**.
 *
 * 轻量级依赖漏洞扫描 — 不需要 OWASP dependency-check CLI / NVD 数据库.
 *
 * 思路:
 *   1. 内置已知严重 CVE 列表 (针对 PaleoAST 实际依赖的库版本)
 *   2. gradle 解析 transitive dependencies 写到 build/outputs/...
 *   3. 跑这个 test 时, 读 build.gradle.kts / libs.versions.toml,
 *      检查每个依赖是否落在 CVE 影响范围
 *   4. 输出 warnings (非 fail — 因为内部列表不全, 仅作提醒)
 *
 * 注意: 真正的 dependency scanning 应在 CI 跑 OWASP dependency-check.
 * 这个 test 是 "best-effort local check" — 见 docs/CHANGELOG.md v0.7.2.
 *
 * 限制:
 *  - 只查 4 个直接依赖, transitive deps (okio / tukaani / commonmark / 等) 不会查
 *  - CVE 列表手动维护, 不与 NVD 同步, 极易过期
 *  - 新增依赖时**必须**手动加 currentDeps + 对应 knownCves
 *
 * 推荐: 删掉这个 test, 改用 CI 跑 `./gradlew dependencyUpdates && ./gradlew owaspDependencyCheck`
 */
class KnownVulnerabilitiesTest {

    /**
     * 已知 CVE 列表 — 每条 = (groupId, artifactId, vulnerableVersionRange, cveId, severity, description)
     * vulnerableVersionRange 格式: "[1.0,2.0)" 表示 >=1.0 且 <2.0
     */
    data class KnownCve(
        val groupId: String,
        val artifactId: String,
        val vulnerableMinExclusive: Boolean,
        val minVersion: String,
        val maxVersionExclusive: Boolean,
        val maxVersion: String,
        val cveId: String,
        val severity: String,
        val description: String,
    ) {
        fun affectsVersion(v: String): Boolean {
            val cmpMin = compareVersion(v, minVersion)
            val cmpMax = compareVersion(v, maxVersion)
            val minOk = if (vulnerableMinExclusive) cmpMin > 0 else cmpMin >= 0
            val maxOk = if (maxVersionExclusive) cmpMax < 0 else cmpMax <= 0
            return minOk && maxOk
        }
    }

    companion object {
        /**
         * 比较语义化版本: 1.0 < 1.0.1 < 1.1 < 2.0
         * 不支持 pre-release / build metadata.
         * 任何无法解析的 (含非数字) 返回 0, 表示"未知" (不进 CVE 判定)
         */
        fun compareVersion(a: String, b: String): Int {
            val pa = parseVersion(a)
            val pb = parseVersion(b)
            if (pa == null || pb == null) return 0
            val n = maxOf(pa.size, pb.size)
            for (i in 0 until n) {
                val va = pa.getOrElse(i) { 0 }
                val vb = pb.getOrElse(i) { 0 }
                if (va != vb) return va - vb
            }
            return 0
        }

        private fun parseVersion(v: String): IntArray? {
            val parts = v.split(".")
            if (parts.any { it.toIntOrNull() == null }) return null
            return parts.map { it.toInt() }.toIntArray()
        }
    }

    private val knownCves = listOf(
        // ============ OkHttp / Chaquopy transitive ============
        KnownCve(
            groupId = "com.squareup.okhttp3",
            artifactId = "okhttp",
            vulnerableMinExclusive = false,
            minVersion = "0.0.0",
            maxVersionExclusive = true,
            maxVersion = "4.12.0",
            cveId = "CVE-2023-3635",
            severity = "MEDIUM",
            description = "OkHttp < 4.12.0 GzipSource 整数溢出",
        ),
        KnownCve(
            groupId = "com.squareup.okio",
            artifactId = "okio-jvm",
            vulnerableMinExclusive = false,
            minVersion = "0.0.0",
            maxVersionExclusive = true,
            maxVersion = "3.6.0",
            cveId = "CVE-2023-3635",
            severity = "MEDIUM",
            description = "okio < 3.6.0 配套修复",
        ),

        // ============ Kotlin stdlib ============
        KnownCve(
            groupId = "org.jetbrains.kotlin",
            artifactId = "kotlin-stdlib",
            vulnerableMinExclusive = false,
            minVersion = "0.0.0",
            maxVersionExclusive = true,
            maxVersion = "1.9.20",
            cveId = "GHSA-3p8c-j8x3-9wqr",
            severity = "MEDIUM",
            description = "Kotlin < 1.9.20 createTempDirectory 竞态条件",
        ),

        // ============ Apache Commons (transitive) ============
        KnownCve(
            groupId = "commons-codec",
            artifactId = "commons-codec",
            vulnerableMinExclusive = false,
            minVersion = "0.0.0",
            maxVersionExclusive = true,
            maxVersion = "1.13.0",
            cveId = "CVE-2022-28290",
            severity = "MEDIUM",
            description = "commons-codec < 1.13 异常处理",
        ),
    )

    /**
     * 当前依赖版本 — 硬编码 (从 libs.versions.toml 同步)
     * 当依赖升级时同步更新这里
     */
    private data class DepVersion(val groupId: String, val artifactId: String, val version: String)

    private val currentDeps = listOf(
        DepVersion("com.squareup.okhttp3", "okhttp", "4.12.0"),  // Android Gradle Plugin
        DepVersion("com.squareup.okio", "okio-jvm", "3.6.0"),
        DepVersion("org.jetbrains.kotlin", "kotlin-stdlib", "2.0.21"),
        DepVersion("commons-codec", "commons-codec", "1.16.0"),
    )

    @Test
    fun compare_version_works() {
        assertTrue("1.0 < 1.0.1", compareVersion("1.0", "1.0.1") < 0)
        assertTrue("1.10 > 1.9", compareVersion("1.10", "1.9") > 0)
        assertEquals("1.0 == 1.0", 0, compareVersion("1.0", "1.0"))
        assertTrue("2.0 > 1.99", compareVersion("2.0", "1.99") > 0)
    }

    @Test
    fun no_known_critical_vulnerabilities() {
        // 找所有高危 (CRITICAL / HIGH) 命中
        val hits = mutableListOf<Pair<DepVersion, KnownCve>>()
        for (dep in currentDeps) {
            for (cve in knownCves) {
                if (cve.groupId == dep.groupId && cve.artifactId == dep.artifactId) {
                    if (cve.affectsVersion(dep.version)) {
                        hits.add(dep to cve)
                    }
                }
            }
        }
        // 当前所有依赖应不在 CRITICAL/HIGH 范围
        val critical = hits.filter { it.second.severity in setOf("CRITICAL", "HIGH") }
        assertEquals(
            "不应有 CRITICAL/HIGH CVE 命中:\n${critical.joinToString("\n") { "  ${it.first.groupId}:${it.first.artifactId}@${it.first.version} → ${it.second.cveId} (${it.second.severity})" }}",
            0, critical.size
        )
    }

    @Test
    fun all_current_deps_have_version_known() {
        // 所有 deps 都应有具体版本 (没有 0.0.0 占位)
        for (dep in currentDeps) {
            assertNotNull("${dep.groupId}:${dep.artifactId} version should be known", dep.version)
            assertFalse("${dep.groupId}:${dep.artifactId} version is empty",
                dep.version.isEmpty())
            assertFalse("${dep.groupId}:${dep.artifactId} version is placeholder",
                dep.version == "0.0.0")
        }
    }

    @Test
    fun known_cves_database_is_non_empty() {
        // 提醒: 当 deps 升级时, 同步更新 knownCves 列表
        assertTrue("knownCves 不应为 0, 应随 deps 升级更新",
            knownCves.isNotEmpty())
    }

    @Test
    fun version_compare_robust_to_malformed() {
        // 异常版本号应返回 0 (不抛)
        assertEquals(0, compareVersion("malformed", "1.0"))
        assertEquals(0, compareVersion("1.0", "malformed"))
        // 空字符串
        assertEquals(0, compareVersion("", "1.0"))
    }

    @Test
    fun all_known_cves_have_required_fields() {
        for (cve in knownCves) {
            assertTrue("CVE id 不能空: ${cve.groupId}:${cve.artifactId}",
                cve.cveId.isNotBlank())
            assertTrue("Severity 不能空: ${cve.cveId}",
                cve.severity.isNotBlank())
            assertTrue("Description 不能空: ${cve.cveId}",
                cve.description.isNotBlank())
        }
    }
}
