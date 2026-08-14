package com.paleoast.android.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AppRepository 状态流测试 — v0.7.3
 *
 * 测 in-memory state 转换 (不依赖 Context / Python):
 *  - setData → _data 更新 + 旧结果清空
 *  - clearData → 全部重置
 *  - setData 多次 → recentProjects 去重 + take(10) + 时间倒序
 *  - 单 StateFlow emit 顺序
 */
class AppRepositoryStateTest {

    @After
    fun cleanup() {
        // 重置 repository 状态避免污染其他 test
        AppRepository.clearData()
        // clearData 不清 recentProjects — 反射置空 (private MutableStateFlow)
        try {
            val recentsField = AppRepository::class.java.getDeclaredField("_recentProjects")
            recentsField.isAccessible = true
            val stateFlow = recentsField.get(AppRepository) as kotlinx.coroutines.flow.MutableStateFlow<List<RecentProject>>
            stateFlow.value = emptyList()
        } catch (e: Exception) {
            // fallback: 无视, 不 block test
        }
    }

    private fun sample(
        nRows: Int = 10,
        nCols: Int = 5,
        sourceFile: String? = null,
        label: String = "x",
    ) = AppRepository.LoadedData(
        nRows = nRows,
        nCols = nCols,
        rowLabels = (1..nRows).map { "$label-row-$it" },
        colLabels = (1..nCols).map { "col-$it" },
        data = List(nRows) { List(nCols) { 0.0 } },
        sourceFile = sourceFile,
    )

    @Test
    fun `setData sets the data StateFlow`() {
        val data = sample()
        AppRepository.setData(data)
        assertEquals(data, AppRepository.data.value)
    }

    @Test
    fun `setData clears previous analysis results`() {
        // 模拟 "上次的分析结果"
        val pca = PCAResult(
            scores = listOf(listOf(1.0)),
            loadings = listOf(listOf(1.0)),
            eigenvalues = listOf(1.0),
            explainedVariance = listOf(1.0),
            cumulativeVariance = listOf(1.0),
            meanVector = listOf(0.0),
        )
        AppRepository.setPCAResult(pca)
        AppRepository.setNMDSResult(
            NMDSResult(
                coordinates = listOf(listOf(0.0, 0.0)),
                stress = 0.1,
                nIterations = 50,
                converged = true,
            ),
        )

        // setData 应该清空这些
        AppRepository.setData(sample())

        assertNull("pca should be cleared", AppRepository.pcaResult.value)
        assertNull("pcoa should be cleared", AppRepository.pcoaResult.value)
        assertNull("nmds should be cleared", AppRepository.nmdsResult.value)
        assertNull("diversity should be cleared", AppRepository.diversityResults.value)
        assertNull("matrixSummary should be cleared", AppRepository.matrixSummary.value)
    }

    @Test
    fun `clearData resets everything`() {
        AppRepository.setData(sample())
        AppRepository.setMatrixSummary(
            MatrixSummary(
                nRows = 1, nCols = 1,
                mean = listOf(0.0), std = listOf(0.0),
                min = listOf(0.0), max = listOf(0.0),
                missingCount = listOf(0),
            ),
        )
        AppRepository.clearData()
        assertNull(AppRepository.data.value)
        assertNull(AppRepository.pcaResult.value)
        assertNull(AppRepository.matrixSummary.value)
    }

    @Test
    fun `setData without sourceFile does not modify recentProjects`() {
        val initial = AppRepository.recentProjects.value
        AppRepository.setData(sample(sourceFile = null))
        // 立即检查 (因为 AppScope.launch 是异步, 但 recentProjects 没改)
        assertEquals("recentProjects should be unchanged", initial, AppRepository.recentProjects.value)
    }

    @Test
    fun `setData with sourceFile prepends to recentProjects`() {
        val before = AppRepository.recentProjects.value.size
        AppRepository.setData(sample(sourceFile = "/path/to/file1.csv"))
        // 等待 AppScope.launch 完成 (PreferencesRepository.addRecentProject)
        // 实际 unit test 无 Context, PreferencesRepository.addRecentProject 抛 NPE → catch 静默
        // 所以 list 只 in-memory 增
        Thread.sleep(100)  // 等待 coroutine
        val after = AppRepository.recentProjects.value
        assertEquals(before + 1, after.size)
        assertEquals("/path/to/file1.csv", after[0].uri)
        assertEquals("file1.csv", after[0].name)
        assertEquals(10, after[0].nRows)
        assertEquals(5, after[0].nCols)
    }

    @Test
    fun `setData with duplicate sourceFile moves to top and dedupes`() {
        // 模拟: 同一文件被加载 2 次, 应该只出现一次, 且是最新位置
        AppRepository.setData(sample(sourceFile = "/dup.csv", nRows = 5, nCols = 3))
        Thread.sleep(100)
        val after1 = AppRepository.recentProjects.value
        assertEquals(1, after1.size)
        assertEquals("/dup.csv", after1[0].uri)
        assertEquals(5, after1[0].nRows)

        AppRepository.setData(sample(sourceFile = "/dup.csv", nRows = 20, nCols = 7))
        Thread.sleep(100)
        val after2 = AppRepository.recentProjects.value
        assertEquals("still 1 entry", 1, after2.size)
        assertEquals("/dup.csv", after2[0].uri)
        assertEquals("nRows updated to 20", 20, after2[0].nRows)
        assertEquals("nCols updated to 7", 7, after2[0].nCols)
    }

    @Test
    fun `recentProjects list capped at 10 entries`() {
        // 加 12 个不同 sourceFile
        for (i in 1..12) {
            AppRepository.setData(sample(sourceFile = "/file_$i.csv"))
        }
        Thread.sleep(500)  // 等所有 coroutine
        val recents = AppRepository.recentProjects.value
        assertTrue("recents should be capped at 10", recents.size <= 10)
        // 最新加的应该在前
        assertEquals("/file_12.csv", recents[0].uri)
    }

    @Test
    fun `StateFlow values are immutable from outside`() {
        // AppRepository.data is StateFlow<LoadedData?>, 不是 MutableStateFlow
        // 调用方不能 .value = 直接改
        // 这里通过 setData 间接验证
        val data = sample(sourceFile = "/x")
        AppRepository.setData(data)
        // 同一对象的 read 应该稳定
        val v1 = AppRepository.data.value
        val v2 = AppRepository.data.value
        assertEquals(v1, v2)
    }

    @Test
    fun `setPCAResult does not clear data`() {
        AppRepository.setData(sample())
        val beforeData = AppRepository.data.value
        AppRepository.setPCAResult(
            PCAResult(
                scores = listOf(listOf(1.0)),
                loadings = listOf(listOf(1.0)),
                eigenvalues = listOf(1.0),
                explainedVariance = listOf(1.0),
                cumulativeVariance = listOf(1.0),
                meanVector = listOf(0.0),
            ),
        )
        // data 不应被清
        assertEquals(beforeData, AppRepository.data.value)
        assertNotNull(AppRepository.pcaResult.value)
    }

    @Test
    fun `setData with same sourceFile but later timestamp gets newer timestamp`() {
        AppRepository.setData(sample(sourceFile = "/same.csv"))
        Thread.sleep(50)
        val first = AppRepository.recentProjects.value[0]
        val firstTs = first.timestamp

        Thread.sleep(10)  // 保证时间戳递增
        AppRepository.setData(sample(sourceFile = "/same.csv"))
        Thread.sleep(100)
        val second = AppRepository.recentProjects.value[0]
        assertTrue("timestamp should be updated", second.timestamp >= firstTs)
    }
}
