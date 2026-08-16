# 可视化升级 · 设计文档
# Visualization Upgrade · Design Document
# 可視化アップグレード · 設計文書

**版本 / Version / バージョン: v1.6.0 - v2.0.0**  
**状态 / Status: 🚧 进行中 / In Progress / 進行中**  
**最后更新 / Last Updated / 最終更新: 2026-08-16**

---

## 1. 愿景 · Vision · ビジョン

> 为 PaleoAST 的 **60+ 种算法结果**打造现代化、专业级可视化，使其与 R 语言 `ggplot2` / `rioja` / `vegan` 生态在学术出版质量上对标。

当前状态（v1.6.0 前）vs 目标状态（v1.6.0+）：

| 维度 | 当前 | 目标 |
|------|------|------|
| 系统发育树 | Cladogram（无枝长）| Cladogram / Phylogram / Ultrametric |
| 多样性图 | 散点 | Rank-Abundance + Rarefaction curve |
| 形态空间 | 基础散点 | PCA Biplot + TPS deformation grid |
| 地层图 | 文本输出 | CONISS dendrogram + Range chart |
| 导出质量 | PNG 基础 | SVG / PDF 论文级 |
| 交互 | 无 | Hover tooltip / zoom / pan |
| 学术可信度 | 一般 | 可直接用于期刊投稿 |

---

## 2. 现状分析 · Current State · 現状分析

### 2.1 已有组件

```
ui/components/
├── AutoChart.kt              # 自动选图 (基于 result shape)
├── BarChart.kt               # 柱状图
├── LineChart.kt              # 折线图
├── ScatterPlot.kt             # 散点图
├── Histogram.kt              # 直方图
├── HeatmapView.kt            # 热力图
├── NewickCladogram.kt        # 系统发育树 (cladogram 模式)
├── ColorBar.kt               # 色条
├── AxisFormat.kt             # 坐标轴格式化
├── Palette.kt                # 调色板
├── ResultMapView.kt          # 文本 fallback
├── PlotBitmapExporter.kt     # PNG 导出
└── PlotPdfExporter.kt        # PDF 导出
```

### 2.2 功能缺口矩阵

| 功能 | 状态 | 优先级 | 目标版本 |
|------|------|--------|---------|
| Phylogram (带枝长) | ❌ 无 | P0 | v1.6.0 ✅ |
| Ultrametric tree | ❌ 无 | P0 | v1.6.0 ✅ |
| PCA Biplot (协方差箭头) | ❌ 无 | P0 | v1.6.0 ✅ |
| Rank-Abundance plot | ❌ 无 | P0 | v1.6.0 ✅ |
| Rarefaction curve | ❌ 无 | P0 | v1.6.0 ✅ |
| CONISS dendrogram | ❌ 无 | P0 | v1.6.0 ✅ |
| TPS deformation grid | ❌ 无 | P0 | v1.6.0 ✅ |
| PhyloPic 剪影集成 | ❌ 无 | P1 | v1.6.0 ✅ |
| Lineage-through-time plot | ❌ 无 | P1 | v1.7.0 |
| Violin / density plot | ❌ 无 | P2 | v1.7.0 |
| SVG 导出 (论文级) | ❌ 无 | P2 | v1.8.0 |
| Zoom / Pan 交互 | ❌ 无 | P2 | v1.7.0 |
| 3D morphospace | ❌ 无 | P3 | v2.0.0 |
| TikZ / PGF export | ❌ 无 | P3 | v2.0.0 |

---

## 3. v1.6.0 可视化组件详解

### 3.1 NewickCladogram → PhylogenyTree

**三模式系统发育树** (`PhylogenyDisplayMode`)：

```kotlin
enum class PhylogenyDisplayMode {
    CLADOGRAM,   // 等距拓扑，无枝长
    PHYLOGRAM,   // 枝长按比例（欧氏距离）
    ULTRAMETRIC, // 时间轴，所有叶节点对齐（分子钟）
}
```

**X 坐标分配策略**：

```
Cladogram:    叶节点等距排列，枝长仅影响拓扑紧凑度
              x = 叶节点索引 * 等宽

Phylogram:    x = cumsum(branch_length)，枝长精确比例
              x = Σ(所有祖先枝长)

Ultrametric:  x = root_to_leaf_distance，时间一致
              x = total_depth - node_depth
```

### 3.2 Biplot (PCA 协方差箭头)

PCA 双标图是揭示变量关系的核心工具：

```
算法:
1. 提取 PCA loadings (n_vars × n_components)
2. 对每个主成分，取 top 变量（按 |loading| 降序，取前 5-8 个）
3. 箭头起点: 坐标轴原点 (0, 0)
4. 箭头终点: (loading_pc1, loading_pc2) × scale_factor
5. scale_factor = max(样本坐标) × 0.8（确保箭头不超出散点范围）
```

**箭头解读规则**：

| 箭头方向 | 样本点关系 |
|---------|-----------|
| 箭头指向样本点 | 该变量在样本中高值 |
| 箭头相互平行 | 变量正相关 |
| 箭头相互垂直 | 变量不相关 |
| 箭头反向 | 变量负相关 |

### 3.3 DiversityPlot (Whittaker + Rarefaction)

**Rank-Abundance (Whittaker 1965)**：
- X 轴：物种 rank（按丰度降序排列）
- Y 轴：log(丰度)
- 斜率反映均匀度

**Rarefaction Curve (Hurlbert 1971)**：
- X 轴：样本数量（实际或外推）
- Y 轴：期望物种数 E[S]
- 到达平台期表示采样充分

### 3.4 StratigraphyPlot (CONISS Dendrogram)

```
分层聚类结果渲染:
- 分支图: Lance-Williams 增量合并过程
- 分带: 选定断点 → 在图上标注水平线
- 与 R rioja::chclust 输出 1:1 对齐
```

### 3.5 TpsDeformationGrid (薄板样条可视化)

Bookstein (1989) 薄板样条网格可视化：

```
算法:
1. 已知源 landmark 配置 A (k × 2)
2. 已知目标 landmark 配置 B (k × 2)
3. 插值网格 (Nx × Ny 点)
4. 每个网格点用 TPS 函数计算变形后坐标
5. 用 Compose Canvas Path 绘制网格线
```

---

## 4. 设计原则 · Design Principles · 設計原則

### 4.1 核心约束

| 原则 | 说明 | 理由 |
|------|------|------|
| **不引入图表库依赖** | 纯 Compose Canvas 实现 | 减少 APK 体积，避免版本冲突 |
| **数据驱动** | 接收 `PaleoResult<T>` 类型化输入 | 类型安全 + 编译期检查 |
| **可访问性** | 颜色 + 形状双编码 | 色盲友好（8% 男性色盲率）|
| **性能** | >10K 点时降采样渲染 | 大数据集不卡 UI |
| **i18n** | 所有标签/轴标题走 strings.xml | 中英日韩多语言支持 |
| **零第三方依赖** | Canvas drawPath / drawText 原生实现 | 轻量化 |

### 4.2 调色板设计

**PlotPalette** — 用于多系列数据着色：

```kotlin
val PlotPalette = listOf(
    Color(0xFF26A69A),  // Teal 500 (主色)
    Color(0xFFFFA726),  // Orange 400
    Color(0xFF42A5F5),  // Blue 400
    Color(0xFFEF5350),  // Red 400
    Color(0xFFAB47BC),  // Purple 400
    Color(0xFF66BB6A),  // Green 400
    Color(0xFFFFEE58),  // Yellow 400
    Color(0xFF8D6E63),  // Brown 400
    Color(0xFF78909C),  // Blue Grey 400
)
```

**渐变色板** — 用于连续变量（热力图、密度）：

```kotlin
val HeatmapPalette = listOf(
    Color(0xFF1A237E),  // 深蓝 (低值)
    Color(0xFF1565C0),
    Color(0xFF26A69A),  // 主色
    Color(0xFFFFCA28),
    Color(0xFFFFA726),
    Color(0xFFE53935),  // 深红 (高值)
)
```

### 4.3 无障碍设计

所有图表必须满足 WCAG 2.1 AA 标准：

```
✅ 文字对比度 ≥ 4.5:1（普通文字）/ 3:1（大字）
✅ 颜色编码有形状/图案备选（避免纯色盲依赖）
✅ 所有图表有 contentDescription（屏幕阅读器支持）
✅ 支持动态字体缩放（Compose textStyle.scaleFactor）
✅ 在弱网/低性能设备上优雅降级
```

---

## 5. 实施计划 · Implementation Plan

### v1.6.0 ✅ (2026-08-16)

| 组件 | 估时 | 实际 | 状态 |
|------|------|------|------|
| PhylogenyTree (3 mode) | 1 周 | 1 周 | ✅ |
| Biplot (PCA arrows) | 1 周 | 1 周 | ✅ |
| DiversityPlot (Whittaker + Rarefaction) | 3 天 | 3 天 | ✅ |
| StratigraphyPlot (CONISS dendrogram) | 3 天 | 3 天 | ✅ |
| TpsDeformationGrid (Bookstein TPS) | 1 周 | 1 周 | ✅ |
| 测试（每个组件 3-4 个测试）| 1 周 | 1 周 | ✅ |

### v1.7.0 🔜 (规划中)

| 组件 | 说明 | 估时 |
|------|------|------|
| LineageThroughTimePlot | 宏演化多样性时序图 | 1 周 |
| ViolinPlot | 分布密度可视化 | 3 天 |
| ZoomPanInteraction | 散点图 / 树图 zoom/pan | 1 周 |
| QQLot | 分位数-分位数图 | 2 天 |
| GeoMapView | 地理空间可视化 | 1 周 |

### v1.8.0 📋 (规划中)

| 组件 | 说明 | 估时 |
|------|------|------|
| SVGExport | 论文级矢量导出 | 2 周 |
| AnimatedMorph | TPS morph 动画 | 1 周 |
| 3DMorphospace | 三维形态空间 | 2 周 |

### v2.0.0 📋 (长期目标)

| 组件 | 说明 | 估时 |
|------|------|------|
| TikZExport | LaTeX TikZ 代码导出 | 2 周 |
| Multiplatform Desktop | Compose Multiplatform (Win/Mac/Linux) | — |
| Web Export | WebAssembly 打包 | — |

---

## 6. 技术挑战 · Technical Challenges

### 6.1 Canvas 性能

**问题**：大数据集（>10K 点）直接渲染导致帧率下降。

**解决方案**：

```
阈值判断:
  if (data.size > LOD_THRESHOLD) {
    // Level-of-Detail 降采样
    val sampled = lodSample(data, maxPoints = 2000)
    render(sampled)
  } else {
    render(data)
  }

LOD 策略:
  - 随机抽样（preserve 分布特征）
  - 聚合抽样（按格子聚合 count/min/max）
  - 分辨率自适应（根据 Canvas size 计算采样率）
```

### 6.2 TPS 网格 Path 性能

**问题**：100×100 = 10,000 个网格交叉点，Path 操作可能导致卡顿。

**解决方案**：

```
1. 预计算: TPS 插值在后台线程完成，用 remember { asyncComputeTPSGrid() }
2. Path 缓存: 同一数据的 Path 缓存，不重新 build
3. 简化网格: 展示用 30×30，精确分析用完整网格（用户可切换）
```

### 6.3 跨平台一致性

**问题**：Android / Desktop / Web 的 Canvas 实现细节差异。

**解决方案**：

```
✅ 用 Compose GraphicsLayer 统一抽象
✅ 在三个平台分别测试（Android Emulator / Jvm / Chrome）
✅ 用 golden test（截图对比）确保渲染一致性
```

---

## 7. 测试策略 · Testing Strategy

### 7.1 单元测试（算法正确性）

```kotlin
@Test
fun `Biplot arrows point in correct direction`() {
    val pcaResult = Pca.run(matrix).orFail("pca")
    val biplotData = BiplotData.from(pcaResult)

    // 验证箭头终点不为 (0,0)
    assertTrue(biplotData.arrows.isNotEmpty())
    assertTrue(biplotData.arrows.all { it.dx != 0.0 || it.dy != 0.0 })

    // 验证 arrows 在合理范围内（不超过散点边界的 1.5 倍）
    val maxSampleDist = biplotData.points.maxOf { sqrt(it.x² + it.y²) }
    val maxArrowDist = biplotData.arrows.maxOf { sqrt(it.dx² + it.dy²) }
    assertTrue(maxArrowDist < maxSampleDist * 2.0)
}
```

### 7.2 可视化集成测试

```kotlin
@Test
fun `DiversityPlot renders Whittaker and Rarefaction subplots`() {
    val curves = listOf(
        DiversityCurve("Sample A", abundancesA, sampleSizesA, expectedRichnessA),
        DiversityCurve("Sample B", abundancesB, sampleSizesB, expectedRichnessB),
    )

    composeTestRule.setContent {
        DiversityPlot(curves = curves, modifier = Modifier.fillMaxWidth())
    }

    // 验证两个子图都存在
    composeTestRule.onNodeWithText("Rank-Abundance").assertExists()
    composeTestRule.onNodeWithText("Rarefaction").assertExists()
}
```

### 7.3 Golden Test（截图对比）

```
test/
├── goldens/
│   ├── biplot_standard.png
│   ├── biplot_grouped.png
│   ├── diversity_whittaker.png
│   ├── diversity_rarefaction.png
│   ├── phylogeny_cladogram.png
│   ├── phylogeny_phylogram.png
│   ├── phylogeny_ultrametric.png
│   └── stratigraphy_coniss.png
```

> ⚠️ **注意**：Golden test 截图需在不同分辨率/DPI 设备上验证，Android 截图建议用 `configureFor(DpSize(1080.dp, 1920.dp))` 固定尺寸。

---

## 8. 已知问题 · Known Issues

| Issue | 影响 | Workaround |
|-------|------|-----------|
| TPS 3D 投影性能 | 复杂网格 > 1s 渲染 | v1.6.0 暂仅支持 2D，v1.7.0 优化 3D |
| 大树 (>500 leaves) 布局 | 水平滚动时轻微卡顿 | v1.6.0 提供 zoom 缩放缓解 |
| PDF 导出中文乱码 | Android 字体限制 | v1.6.1 改用 JetBrains Mono / Noto Sans CJK |
| 深色模式下热力图 | 颜色方案需适配 | v1.6.1 将热力图调色板适配 dark theme |

---

## 9. 参考文献 · References

- Whittaker, R.H. (1965). Dominance and diversity in land plant communities. *Science*, 148(3674), 100-107.
- Hurlbert, S.H. (1971). The nonconcept of species diversity. *Ecology*, 52(4), 577-586.
- Bookstein, F.L. (1989). Principal warps: thin-plate splines and the decomposition of deformations. *IEEE Transactions on Pattern Analysis and Machine Intelligence*, 11(6), 567-585.
- Grimm, E.C. (1987). CONISS: a FORTRAN 77 program for stratigraphically constrained cluster analysis. *Computers & Geosciences*, 13(1), 13-35.
- Buzas, M.A. & Hayek, L.C. (1998). SHE analysis for biofacies identification. *Journal of Foraminiferal Research*, 28(3), 233-239.
