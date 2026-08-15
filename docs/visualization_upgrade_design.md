# 可视化升级 — 设计文档 (v1.6.0 - v1.8.0)

## 目标
为 PaleoAST 的 60+ 算法结果打造现代化、专业级可视化, 与 R/ggplot2 生态对标.

## 现状
现有可视化组件 (在 `app/src/main/java/com/paleoast/android/ui/components/`):
- `AutoChart.kt` — 自动选图 (基于 result shape)
- `BarChart.kt`, `LineChart.kt`, `ScatterPlot.kt`, `Histogram.kt` — 基础图
- `HeatmapView.kt` — 热力图
- `NewickCladogram.kt` — 系统发育树 (cladogram 模式, 无枝长)
- `ColorBar.kt`, `AxisFormat.kt`, `Palette.kt` — 辅助
- `ResultMapView.kt` — 文本 fallback
- `PlotBitmapExporter.kt`, `PlotPdfExporter.kt` — 导出

### 缺口
1. **系统发育树**: 只有 cladogram, 无 phylogram (带枝长), 无 ultrametric tree, 无 时间轴
2. **多样性图**: 没有 rank-abundance, 没有 Whittaker plot, 没有 rarefaction curve 高亮
3. **形态空间**: 没有 PCA biplot, 没有 morphospace 3D, 没有 TPS deformation grid
4. **地层**: 没有 CONISS dendrogram, 没有 range chart, 没有 stratigraphic range plot
5. **宏演化**: 没有 lineage-through-time plot, 没有 BAMM-style 速率图
6. **统计**: 没有 Q-Q plot, 没有 violin plot, 没有 density plot
7. **导出**: Bitmap OK, PDF 基础, 缺 SVG 导出 (论文常用), 缺 TikZ export
8. **交互**: 无 hover tooltip, 无 zoom/pan (除主页 basic), 无 cross-screen 联动

## v1.6.0 优先级 (3-4 周)
聚焦 5 个关键图表升级:

### 1. 系统发育树 (NewickCladogram → PhylogenyTree)
**新组件**: `ui/components/PhylogenyTree.kt`
- 支持 cladogram / phylogram (枝长按比例) / ultrametric (时间树)
- 节点: 圆形 (内部) / 剪影 (PhyloPic 集成) / 标签
- 内部节点标签: bootstrap / posterior support
- 交互: 点击节点高亮子树 + tooltip
- 导出: SVG / PNG / Newick 文本

### 2. PCA/MDS 双标图 (ScatterPlot → Biplot)
**新组件**: `ui/components/Biplot.kt`
- PCA: 点 + 协方差向量箭头
- PCoA / NMDS: 仅有散点 (现有 ScatterPlot 已支持)
- 颜色映射: 按组 / 按渐变值
- 形状: 不同 clade 不同形状
- 交互: hover 显示样本名 + 坐标

### 3. 多样性图 (新增 DiversityPlot)
**新组件**: `ui/components/DiversityPlot.kt`
- Rank-abundance 曲线 (S vs log(abundance))
- Rarefaction curve (samples vs E[S])
- 多样本叠加 (每个样本一条曲线)
- 高亮: 关键样本 / 关键 x 值

### 4. CONISS 分带 (新增 StratigraphyPlot)
**新组件**: `ui/components/StratigraphyPlot.kt`
- CONISS dendrogram (与 R rioja::chclust 一致)
- Stratigraphic diagram: 时间轴 + 各 taxon 出现范围
- 颜色编码: depth / abundance
- 集成: 与 Biostrat 计算结果自动联动

### 5. 形态学 TPS 变形网格 (升级 Tps2DTab)
**现有**: 简单 `error = "TPS 完成..."` 文本
**升级**: 
- 显示 deformation grid (现成的 grid 数据, 用 SVG path 渲染薄板样条)
- 动画: morph 动画 (源 → 目标)
- 3D 版本: 等距投影 + 旋转交互

## v1.7.0 优先级 (后续)
- 6. BAMM-style 速率图 (LineageThroughTime)
- 7. 密度图 (Violin / Density / Q-Q)
- 8. 地理地图 (现有 ResultMapView → Leaflet-style 交互)
- 9. SVG 导出 (论文质量)
- 10. Compose Multiplatform Desktop 支持 (高级)

## 设计原则
- **不重造轮子**: 用 Compose Canvas API 直接画 (而非引入 MPAndroidChart 等)
- **数据驱动**: 接收 `Map<String, Any?>` 沿用现有 `AutoChart` 模式
- **可访问性**: 颜色 + 形状双编码 (色盲友好)
- **性能**: 大数据集 (>10K 点) 抽样渲染, 不卡 UI
- **i18n**: 标签/轴 文案走 strings.xml

## 实施步骤 (估 5 周)
1. ✅ 设计文档 (本文)
2. PhylogenyTree 重构 (1 周)
3. Biplot 实现 (1 周)
4. DiversityPlot 实现 (3 天)
5. StratigraphyPlot 实现 (3 天)
6. TPS 网格渲染 (1 周)
7. 整体测试 + 真实数据调试 (1 周)

## 风险
- **Canvas API 限制**: 复杂 SVG 路径 (TPS grid) 可能需要 `Path` API 深度优化
- **性能瓶颈**: 大树 (>1000 leaves) 渲染慢, 需 LOD 抽样
- **动画复杂度**: 形态 morph 动画需要 `Animatable` + 自定义插值
- **测试覆盖**: Canvas 渲染难单测, 主要靠 instrumentation test + 视觉对比截图

## 度量
- 5 个新组件 + 1 个升级组件
- 8-12 个新测试 (算法验证 + 渲染输出 PNG 对比)
- 论文质量导出: SVG 路径, 100% 还原
- 用户感知: 视觉更专业, 导出可直接投稿

## 关联工作
- 配套 PhyloPic 集成 (剪影作为 PhylogenyTree 节点图标)
- 配套 v1.5.0 ErrorMessages (i18n 错误显示, 包括 viz 渲染失败)
- 配套 v1.4.4 PaleoResult<T> (类型化 API, viz 接收 PaleoResult 而非 raw data)
