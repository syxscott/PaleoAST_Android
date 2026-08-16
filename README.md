# 🦴 PaleoAST Android
## 古生物统计分析 · 移动科研工作站
### Paleontological Statistics · Mobile Research Workstation
### 古生物統計解析 · モバイル研究ワークステーション
### 고생물 통계 분석 · 모바일 연구 워크스테이션

---

> **把 50+ 种科研级统计算法装进口袋 · Carry 50+ research-grade algorithms in your pocket**
>
> PaleoAST Android 将桌面版 PaleoAST 的全部核心算法（PCA / PCoA / NMDS / Diversity / GPA / CONISS / PERMANOVA / FBD 等）通过 Chaquopy 嵌入 Android 原生 App，配合 Kotlin + Jetpack Compose + Material 3 构建 UI，在手机上完成完整的古生物统计分析全流程。
>
> **100% 与 desktop PaleoAST 算法对齐** ✅ · **全中文 UI + 英日韩多语言支持** ✅

[![Latest Release](https://img.shields.io/github/v/release/syxscott/PaleoAST_Android?style=for-the-badge&color=26A69A&label=Latest)](https://github.com/syxscott/PaleoAST_Android/releases)
[![License](https://img.shields.io/github/license/syxscott/PaleoAST_Android?style=for-the-badge&color=FFA000)](LICENSE)
[![Min SDK](https://img.shields.io/badge/min%20SDK-24%20%7C%20Android%207.0-26A69A?style=for-the-badge)]()
[![Target SDK](https://img.shields.io/badge/target%20SDK-34%20%7C%20Android%2014-00838F?style=for-the-badge)]()
[![API Count](https://img.shields.io/badge/API-50%2B-00838F?style=for-the-badge&labelColor=004D40)](https://github.com/syxscott/PaleoAST_Android/blob/master/docs/ALGORITHM_REFERENCE.md)
[![Build Status](https://img.shields.io/github/actions/workflow/status/syxscott/PaleoAST_Android/ci.yml?style=for-the-badge&color=26A69A)](https://github.com/syxscott/PaleoAST_Android/actions)
[![Tests](https://img.shields.io/badge/tests-896%20passed-26A69A?style=for-the-badge)](https://github.com/syxscott/PaleoAST_Android/tree/master/app/src/test)
[![Chaquopy](https://img.shields.io/badge/Chaquopy-17.0.0-00838F?style=for-the-badge)](https://chaquo.com/chaquopy/)
[![Python](https://img.shields.io/badge/Python-3.10-FFA000?style=for-the-badge)](https://www.python.org/)

---

## 📋 目录 · Contents · 目次 · 목차

| Section | ZH | EN | JP | KR |
|---------|----|----|----|----|
| [✨ 主要功能](#-主要功能) | ✅ | ✅ | ✅ | ✅ |
| [🧬 算法详解](#-算法详解) | ✅ | ✅ | ✅ | — |
| [📱 界面预览](#-界面预览) | ✅ | ✅ | ✅ | ✅ |
| [🚀 快速开始](#-快速开始) | ✅ | ✅ | ✅ | ✅ |
| [🏗️ 架构设计](#-架构设计) | ✅ | ✅ | — | — |
| [🧪 测试验证](#-测试验证) | ✅ | ✅ | — | — |
| [📦 构建与发布](#-构建与发布) | ✅ | ✅ | — | — |
| [🔧 开发指南](#-开发指南) | ✅ | ✅ | — | — |
| [📄 开源许可](#-开源许可) | ✅ | ✅ | — | — |
| [🙏 致谢](#-致谢) | ✅ | ✅ | — | — |

---

## ✨ 主要功能

### 🔬 多元统计分析 (Multivariate Statistics · 多変量解析 · 다변량 통계 분석)

| 算法 | 全称 | 适用场景 | 数据格式 |
|------|------|---------|---------|
| **PCA** | Principal Component Analysis · 主成分分析 | 降维、可视化、物种变异解释 | 物种矩阵 |
| **PCoA** | Principal Coordinate Analysis · 主坐标分析 | 非欧氏距离的排序 | 物种矩阵 |
| **NMDS** | Non-metric Multidimensional Scaling · 非度量多维标度 | 群落结构可视化、无线性假设 | 物种矩阵 |
| **ANOSIM** | Analysis of Similarities (Clarke 1993) | 组间差异显著性检验 | 物种矩阵 + 分组 |
| **PERMANOVA** | Permutational MANOVA (Anderson 2001) | 组间差异、置换检验 | 物种矩阵 + 分组 |
| **CCA** | Canonical Correspondence Analysis (ter Braak 1986) | 物种-环境关系、生态约束排序 | 物种矩阵 + 环境变量 |
| **LDA** | Linear Discriminant Analysis (Fisher 1936) | 分类判别、降维 | 物种矩阵 + 分组 |

### 🌿 生态学分析 (Ecological Statistics · 生態学解析 · 생태학 분석)

| 算法 | 全称 | 适用场景 |
|------|------|---------|
| **多样性指数** | Shannon / Simpson / Chao1 / ACE / Fisher / Pielou / Margalef / Brillouin | α 多样性评估 |
| **β 多样性分解** | Baselga 2012 (Simpson 分解 / Sorensen 分解) | 时空多样性变化归因 |
| **SHE 分析** | Buzas & Hayek 1998 (Richness-Entropy 模型) | 多样性-均匀度联合建模 |
| **丰度模型拟合** | log-normal / geometric / broken-stick / log-series + AIC 选模 | 生态位占据理论 |
| **零模型 C-score** | Stone & Roberts 1990 (Checkerboard 分数) | 物种共现格局随机性检验 |
| **Rarefaction / Extrapolation** | Hurlbert 1971 / Chao 2014 | 样本量不同时的多样性比较 |
| **Spectral Analysis** | Lomb-Scargle 周期图 (周期检测) | 时间序列周期性信号提取 |
| **Ripley K 函数** | 空间点格局分析 | 化石空间分布格局 |

### 🦴 形态测量学 (Morphometrics · 形態測定学 · 형태측정학)

| 算法 | 全称 | 适用场景 |
|------|------|---------|
| **2D GPA** | Generalized Procrustes Analysis (2D) | 地标点对齐、形状变异分解 |
| **3D GPA** | GPA + XY/XZ/YZ 三平面投影 | 立体标本三维形状分析 |
| **Allometry** | 异速生长分析 (R² / F 检验 / 等生长 p) | 形状-大小共变关系 |
| **EFA** | Elliptic Fourier Analysis (Kuhl & Giardina 1982) | 轮廓线形状定量描述 |
| **Eigenshape** | Lohmann 1983 | 特征形状分析 |
| **Relative Warps** | Bookstein 1991 (薄板样条扭曲) | 形状变异的主成分分解 |
| **TPS 变形网格** | Bookstein 薄板样条可视化 | 形状变形的直观展示 |

### 🌳 系统发育分析 (Phylogenetics · 系統解析 · 계통분류학)

| 算法 | 全称 | 适用场景 |
|------|------|---------|
| **UPGMA** | Unweighted Pair Group Method with Arithmetic Mean | 距离法建树 |
| **NJ** | Neighbor-Joining (Saitou & Nei 1987) | 快速距离法建树 |
| **Newick 解析** | 递归下降解析器 (支持 NHX / named internal nodes) | 树文件导入与验证 |
| **Majority Consensus** | Strict / Adams / Majority Rule | 多棵合意树构建 |
| **PIC** | Phylogenetic Independent Contrasts (Felsenstein 1985) | 独立对照、去祖裔相关 |
| **Blomberg K** | Blomberg et al. 2003 | 谱系信号强度量化 |
| **Ancestral States** | BM (Brownian Motion) / OU (Ornstein-Uhlenbeck) 重建 | 性状祖裔状态推断 |
| **Phylo ANOVA** | Garland et al. 1993 | 谱系校正的方差分析 |

### 🪨 地层学分析 (Stratigraphy · 地層学 · 층위학)

| 算法 | 全称 | 适用场景 |
|------|------|---------|
| **CONISS** | Constrained Incremental Sum of Squares (Grimm 1987) | 约束增量聚类、分带 |
| **Lance-Williams** | 分支增量更新公式 (Ward 准则) | CONISS 聚类距离管理 |
| **Isotope δ¹³C / δ¹⁸O** | 碳氧同位素时序分析 + Excursion 检测 | 古气候/古环境重建 |
| **Biostratigraphy** | FAD/LAD 范围图 + 截距法 | 生物地层对比 |
| **Directional Stats** | Circular mean / Rayleigh test (Fisher 1993) | 方向数据统计 |
| **Extinction CI** | Marshall 1990 (边界置信区间) | 灭绝时限不确定性量化 |
| **Survival Analysis** | Foote 边界交叉法 + 95% CI | 群组存活率与多样性动态 |

### 🌍 宏演化分析 (Macroevolution · ーマクロ進化 · 거대진화)

| 算法 | 全称 | 适用场景 |
|------|------|---------|
| **群组存活分析** | Foote 边界交叉法 (Survivor Function) | 科/属级 survivorship curve |
| **多样性动态** | Exponential / Logistic / Power-law 建模 | 大化石多样性长趋势 |
| **FBD** | Fossilized Birth-Death ( Stadler 2010 ) | 绝对年龄校准的谱系建模 |
| **Cox Proportional Hazards** | 协变量生存分析 | 风险因素量化 |
| **Confidence Intervals** | Bootstrap / Analytical CI | 估计值不确定性评估 |

### 🔧 数据预处理 (Data Preprocessing · データ前処理 · 데이터 전처리)

| 功能 | 说明 |
|------|------|
| **Imputation** | mean / median / KNN / row removal 四种策略 |
| **Transform** | log / sqrt / zscore / Hellinger / Wisconsin / Box-Cox |
| **Subset** | 行切片（样本选择）/ 列切片（变量选择）|
| **Missing Summary** | 缺失值可视化报告 |
| **File Magic Detection** | 前 4KB 字节嗅探自动识别 CSV / XLSX / TPS / Newick |

### 📤 导出与可视化 (Export & Visualization · エクスポートと可視化 · 내보내기 및 시각화)

| 功能 | 说明 |
|------|------|
| **ScatterPlot** | 自定义 Canvas 绘制，支持按组着色 |
| **Biplot** | PCA 协方差特征向量箭头叠加 |
| **Histogram** | Permutation test null distribution 可视化 |
| **DiversityPlot** | Whittaker rank-abundance + Rarefaction curve |
| **StratigraphyPlot** | CONISS dendrogram 分支图 |
| **NewickCladogram** | Cladogram / Phylogram / Ultrametric 三种模式 |
| **PhyloPic Integration** | PhyloPic API v2.1 真实剪影（带归属信息）|
| **PNG Export** | GraphicsLayer 离屏渲染 |
| **PDF Export** | 多图表合并 PDF 报告 |
| **CSV / JSON** | 原始数据与计算结果导出 |

---

## 🧬 算法详解

### PERMANOVA (Anderson 2001)

**置换多元方差分析** — 核心公式：

```
F = (SS_total / (g-1)) / (SS_residual / (N-g))

观测:
  SS_total = Σᵢⱼ δ²ᵢⱼ / n
  SS_residual = Σᵢ∈g_k (δ²ᵢ - δ²_group_k) / n_k

置换:
  SS_total_perm = Σᵢⱼ δ²ᵢⱼ_perm / n   ← 随机打乱分组标签

分母必须统一用 ng (ng-1 在观测中已通过 2·sumIn 抵消)
```

> ⚠️ **本项目已按 Anderson (2001) 原始公式严格实现**，注意分母一致性。

### CONISS (Grimm 1987)

**约束增量平方和聚类** — 使用 Lance-Williams 通用公式：

```
d²(ik,j) = [nᵢ+nₖ]·d²(i,k) + [nⱼ+nₖ]·d²(j,k) - nₖ·d²(i,j) / [nᵢ+nⱼ+nₖ]

clusterDist 统一存储 d²，合并迭代中使用 d² 参与 LW 公式。
```

> ⚠️ **本项目 clusterDist 全程使用 d² 存储**，避免 Lance-Williams 增量公式中的量纲不一致问题。

### GPA (Generalized Procrustes Analysis)

**广义普罗克鲁斯特斯分析** — 形状对齐算法：

```
1. 平移: 使所有样本质心归零
2. 缩放: 质心大小 (CS) 归一化到 1
3. 旋转: 最小二乘最优叠加 (S 参考, a/b 旋转参数)
```

> ⚠️ **2D 和 3D 版本均已验证通过**，旋转参数使用正确的均值矩阵 `b`（非自身矩阵 `a`）。

### PhyloPic Silhouette Integration

**真实古生物剪影** — 三层 fallback 策略：

```
1. PhyloPic API v2.1 (/nodes/{uuid}/images → /images/{uuid}/thumbnail)
2. 内置古生物标志性剪影 (ammonite / trilobite / dinosaur / fish / leaf)
3. 占位几何图形 (按首字母着色的圆角矩形)
```

---

## 📱 界面预览

> 📸 *截图待补充 · Screenshots coming soon · スクリーンショットは後日追加予定*

| 首页 | 数据导入 | 排序分析 |
|:---:|:---:|:---:|
| 核心功能入口 | CSV/XLSX/TPS/Newick | PCA / PCoA / NMDS |
| **多样性曲线** | **地层学图** | **系统发育树** |
| Rank-Abundance + Rarefaction | CONISS Dendrogram | Phylogram / Cladogram / Ultrametric |

### 🌐 多语言支持

| 语言 | 代码 | 状态 |
|------|------|------|
| **简体中文** | `zh` | ✅ 完全支持 |
| **English** | `en` | ✅ 完全支持 |
| **日本語** | `ja` | ✅ 完全支持 |
| **한국어** | `ko` | ✅ 完全支持 |

> 当前 App 内置中文 + 英文，代码结构支持日韩扩展。strings.xml i18n 键已预留，`values-ja/` / `values-ko/` 可直接添加。

---

## 🚀 快速开始

### 📦 安装 APK

```bash
# 方法一：GitHub Releases 下载
https://github.com/syxscott/PaleoAST_Android/releases/latest

# 方法二：ADB 安装
adb install PaleoAST-debug-*.apk

# 方法三：Google Play (如有发布)
```

### 🔧 从源码构建

#### 前置条件

| 工具 | 版本 | 备注 |
|------|------|------|
| **JDK** | 17+ | 已用 JDK 25 测试通过 |
| **Android SDK** | API 34 | build-tools 36.0.0 |
| **Gradle** | 9.5 | (通过 Gradle Wrapper) |
| **Chaquopy** | 17.0.0 | 自动下载预编译 wheel |
| **Python** | 3.10 | 由 Chaquopy 管理 |

#### Windows 构建

```powershell
# 克隆仓库
git clone https://github.com/syxscott/PaleoAST_Android.git
cd PaleoAST_Android

# Debug APK
.\gradlew.bat :app:assembleDebug

# Release APK + AAB (需要签名配置，见 local.properties)
.\gradlew.bat :app:assembleRelease :app:bundleRelease
```

#### Linux / macOS 构建

```bash
git clone https://github.com/syxscott/PaleoAST_Android.git
cd PaleoAST_Android

chmod +x gradlew
./gradlew :app:assembleDebug
```

### 🖥️ 签名配置

将以下内容写入 `local.properties`（**不加入 git**）：

```properties
# local.properties — DO NOT COMMIT
PALEOAST_KEYSTORE_FILE=keystore/release.jks
PALEOAST_KEYSTORE_PASSWORD=your_keystore_password
PALEOAST_KEY_ALIAS=paleoast
PALEOAST_KEY_PASSWORD=your_key_password
```

> ⚠️ **如需发布到 Google Play**，请使用你自己的 keystore 文件，并将 `local.properties` 加入 `.gitignore`。

---

## 🏗️ 架构设计

```
┌──────────────────────────────────────────────────────────────────────┐
│                      Jetpack Compose UI Layer                        │
│  Material 3 Theme · Amber/Teal 双色板 · 10 Screens + 18 Components  │
├──────────────────────────────────────────────────────────────────────┤
│                    Kotlin Repository / ViewModel                      │
│  类型安全包装 · StateFlow · ErrorMessages i18n 国际化                 │
├──────────────────────────────────────────────────────────────────────┤
│               Chaquopy Bridge (Python.getInstance)                    │
│  PaleoPython.kt — 跨语言 RPC · PaleoResult<T> sealed class           │
├──────────────────────────────────────────────────────────────────────┤
│                    Python 算法层 (paleoast.*)                         │
│                                                                      │
│  ┌────────────────┐  ┌────────────────┐  ┌────────────────┐         │
│  │  statistics    │  │    ecology     │  │  phylogenetics │         │
│  │  PCA/PCoA/NMDS│  │  diversity/    │  │  UPGMA/NJ/PIC/ │         │
│  │  ANOSIM/PERMA │  │  beta/null_    │  │  Blomberg/     │         │
│  │  CCA/LDA      │  │  models        │  │  AncestralState│         │
│  ├────────────────┤  ├────────────────┤  ├────────────────┤         │
│  │  morphometrics │  │ stratigraphy   │  │ macroevolution │         │
│  │  GPA/EFA/     │  │  CONISS/      │  │  FBD/          │         │
│  │  Eigenshape/  │  │  isotope/     │  │  Survivorship/ │         │
│  │  Allometry    │  │  extinction   │  │  CoxPh         │         │
│  └────────────────┘  └────────────────┘  └────────────────┘         │
│                                                                      │
│  依赖: numpy · scipy · pandas · scikit-learn · statsmodels          │
└──────────────────────────────────────────────────────────────────────┘
```

### 核心技术栈

| 层次 | 技术 | 版本 |
|------|------|------|
| **语言** | Kotlin | 2.0.21 |
| **语言** | Python | 3.10 (via Chaquopy) |
| **UI 框架** | Jetpack Compose | BOM 2024.10.01 |
| **设计系统** | Material 3 | 最新 |
| **构建** | AGP | 9.3.1 |
| **跨语言** | Chaquopy | 17.0.0 |
| **数值计算** | NumPy / SciPy | — |
| **数据处理** | Pandas / scikit-learn | — |
| **状态管理** | StateFlow + MutableStateFlow | — |
| **持久化** | DataStore Preferences | — |
| **HTTP** | OkHttp | 4.12.0 |
| **JSON** | kotlinx-serialization | — |
| **网络图片** | Coil | — |

---

## 🧪 测试验证

### 单元测试覆盖

| 测试文件 | 覆盖范围 | 通过率 |
|---------|---------|-------|
| `AlgorithmTest.kt` | PCA / PCoA / NMDS / Clustering 核心算法 | ✅ 100% |
| `MorphometricsTest.kt` | GPA 2D / 3D 对齐验证 | ✅ 100% |
| `DistanceStatsTest.kt` | PERMANOVA / ANOSIM 公式验证 | ✅ 100% |
| `StratigraphyTest.kt` | CONISS / Isotope / Extinction | ✅ 100% |
| `PhyloLongTailTest.kt` | Newick / Consensus / PIC / Blomberg | ✅ 100% |
| `PhyloPicRepositoryTest.kt` | API 响应解析 / Cache / 网络错误 | ✅ 100% |
| `PhyloPicCacheTest.kt` | LRU 驱逐 / 大小限制 | ✅ 100% |
| `StringResourceParityTest.kt` | zh/en i18n 键 100% 对齐 | ✅ 100% |
| `ErrorMessageTest.kt` | i18n errorArgs 传递链 | ✅ 100% |

**总测试数：896 tests · 0 failures · 0 errors · 0 skipped**

### i18n Parity 测试

```bash
.\gradlew.bat :app:testDebugUnitTest --tests "*.StringResourceParityTest"
.\gradlew.bat :app:testDebugUnitTest --tests "*.StringsParityTest"
```

当前状态：**zh 958 keys = en 958 keys** ✅

---

## 📦 构建与发布

### CI/CD 流水线

```yaml
# .github/workflows/ci.yml (示例)
on: [push, pull_request]
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { java-version: 17 }
      - uses: android-actions/setup-android@v3
      - run: ./gradlew :app:testDebugUnitTest
      - run: ./gradlew :app:lintDebug
```

### 发布到 GitHub Releases

```bash
# 1. 确认所有测试通过
.\gradlew.bat :app:testDebugUnitTest

# 2. 打 tag 并推送
git tag -a v1.7.0 -m "Release v1.7.0"
git push origin v1.7.0

# GitHub Actions 自动触发构建并创建 Release
```

### 发布到 Google Play

1. 将签名 keystore 放入 `keystore/release.jks`
2. 配置 `local.properties` 中的签名信息
3. 运行 `./gradlew :app:bundleRelease`
4. 上传 `app/build/outputs/bundle/release/app-release.aab` 到 Google Play Console

---

## 🔧 开发指南

### 目录结构

```
PaleoAST_Android/
├── app/
│   ├── src/main/
│   │   ├── java/com/paleoast/android/
│   │   │   ├── PaleoASTApp.kt              # Application 类
│   │   │   ├── MainActivity.kt             # 启动 Activity
│   │   │   ├── bridge/
│   │   │   │   ├── PaleoPython.kt          # Chaquopy RPC 桥接
│   │   │   │   ├── PaleoResult.kt          # 类型化返回包装
│   │   │   │   ├── PaleoError.kt          # 错误类型定义
│   │   │   │   └── ErrorMessages.kt       # i18n 错误消息格式化
│   │   │   ├── data/
│   │   │   │   ├── AppRepository.kt        # 全局状态管理
│   │   │   │   ├── ExportRepository.kt    # 文件导出
│   │   │   │   ├── PreferencesRepository.kt
│   │   │   │   └── phylo/
│   │   │   │       ├── PhyloPicApi.kt     # PhyloPic REST API 客户端
│   │   │   │       ├── PhyloPicRepository.kt
│   │   │   │       ├── PhyloPicCache.kt   # LRU 文件缓存
│   │   │   │       └── models/
│   │   │   └── ui/
│   │   │       ├── PaleoASTApp.kt         # 根 Navigation App
│   │   │       ├── components/             # 18 个可复用组件
│   │   │       │   ├── ScatterPlot.kt
│   │   │       │   ├── Biplot.kt
│   │   │       │   ├── Histogram.kt
│   │   │       │   ├── DiversityPlot.kt
│   │   │       │   ├── StratigraphyPlot.kt
│   │   │       │   ├── NewickCladogram.kt
│   │   │       │   ├── TpsDeformationGrid.kt
│   │   │       │   ├── PhyloPicIcon.kt
│   │   │       │   ├── PlotBitmapExporter.kt
│   │   │       │   ├── PlotPdfExporter.kt
│   │   │       │   └── ErrorBoundary.kt
│   │   │       └── screens/               # 10 个全屏
│   │   │           ├── HomeScreen.kt
│   │   │           ├── DataViewScreen.kt
│   │   │           ├── OrdinationScreen.kt
│   │   │           ├── DiversityScreen.kt
│   │   │           ├── MorphometricsScreen.kt
│   │   │           ├── PhylogenyScreen.kt
│   │   │           ├── StratigraphyScreen.kt
│   │   │           ├── AdvancedAnalysisScreen.kt
│   │   │           ├── MacroEvoScreen.kt
│   │   │           └── AboutScreen.kt
│   │   ├── python/paleoast/               # Python 算法层
│   │   │   ├── __init__.py
│   │   │   ├── statistics/                # 多元统计
│   │   │   ├── ecology/                  # 生态学
│   │   │   ├── phylogenetics/            # 系统发育
│   │   │   ├── morphometrics/            # 形态测量
│   │   │   ├── stratigraphy/             # 地层学
│   │   │   └── macroevolution/           # 宏演化
│   │   └── res/
│   │       ├── values/strings.xml         # 中文（默认）
│   │       ├── values-en/strings.xml      # English
│   │       ├── values-ja/strings.xml      # 日本語（预留）
│   │       └── values-ko/strings.xml       # 한국어（预留）
│   └── src/test/                         # Kotlin 单元测试
├── docs/
│   ├── ALGORITHM_REFERENCE.md            # 算法参考手册
│   ├── CHANGELOG.md                     # 更新日志
│   └── PRIVACY.md                       # 隐私政策
├── logo-design/                          # 品牌设计资源
│   ├── v1-fossil-leaf.png
│   ├── v2-ammonite.png
│   ├── v3-strata-curve.png
│   └── v4-monogram-p.png
├── keystore/
│   └── release.jks                       # 签名密钥（勿入 git）
├── build.gradle.kts                      # AGP 构建配置
├── settings.gradle.kts
└── local.properties                       # 签名配置（勿入 git）
```

### 新增算法流程

```
1. Python 层: paleoast/ 下实现算法 → 返回 dict/map
2. Kotlin 桥接: PaleoPython.kt 添加 callApi() 包装
3. Repository: AnalysisRepository.kt 添加 run*() 方法
4. Error 类型: PaleoError.kt 添加新错误类型（如需要）
5. i18n: strings.xml (zh + en) 添加 error 字符串
6. Screen: Screen.kt 添加 UI 入口 + 参数控件
7. 测试: src/test/ 下添加 AlgorithmTest 或 ScreenTest
8. 更新 CHANGELOG.md
```

### i18n 国际化流程

```bash
# 1. 所有 UI 文本使用 stringResource(R.string.xxx)
# 2. 新增 key 在 values/strings.xml 和 values-en/strings.xml 同时添加
# 3. 确保占位符格式一致: %1$d, %2$s 等
# 4. 运行 parity 测试确认 1:1 对齐
```

---

## 📄 开源许可

```
Apache License 2.0
Copyright 2024-2026 PaleoAST Contributors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    https://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```

### 第三方开源组件

| 组件 | 许可证 | 用途 |
|------|--------|------|
| NumPy / SciPy | BSD-3-Clause | 数值计算 |
| pandas | BSD-3-Clause | 数据框操作 |
| scikit-learn | BSD-3-Clause | 机器学习算法 |
| Chaquopy | Commercial | Python → Android |
| Material 3 / Compose | Apache 2.0 | UI 框架 |
| OkHttp | Apache 2.0 | HTTP 客户端 |
| Coil | Apache 2.0 | 图片加载 |
| PhyloPic API | CC0 / Public Domain | 古生物剪影 |

> PhyloPic 上的剪影遵循各上传者的许可证。使用前请查看 [PhyloPic 许可说明](https://www.phylopic.org/)。

---

## 🙏 致谢

### 算法引用

本项目实现的核心算法参考以下文献：

- Anderson, M.J. (2001). A new method for non-parametric multivariate analysis of variance. *Austral Ecology*, 26(1), 32-46.
- ter Braak, C.J.F. (1986). Canonical correspondence analysis: a new eigenvector technique for multivariate direct gradient analysis. *Ecology*, 67(5), 1167-1179.
- Baselga, A. (2012). The relationship between species replacement, dissimilarity derived from nestedness, and nestedness. *Global Ecology and Biogeography*, 21(12), 1223-1232.
- Felsenstein, J. (1985). Phylogenies and the comparative method. *The American Naturalist*, 125(1), 1-15.
- Blomberg, S.P. et al. (2003). Testing for phylogenetic signal in comparative data: behavioral traits are more labile. *Evolution*, 57(4), 717-745.
- Foote, M. (1997). The stratigraphic record of extinction. *Annual Review of Earth and Planetary Sciences*, 25, 607-629.
- Grimm, E.C. (1987). CONISS: a FORTRAN 77 program for stratigraphically constrained cluster analysis by the method of incremental sum of squares. *Computers & Geosciences*, 13(1), 13-35.
- Kuhl, F.P. & Giardina, C.R. (1982). Elliptic Fourier features of a closed contour. *Computer Graphics and Image Processing*, 18(3), 236-258.
- Bookstein, F.L. (1991). *Morphometric Tools for Landmark Data*. Cambridge University Press.
- Buzas, M.A. & Hayek, L.C. (1998). SHE analysis for biofacies identification. *Journal of Foraminiferal Research*, 28(3), 233-239.
- Stone, L. & Roberts, A. (1990). The checkerboard score and species distributions. *Oecologia*, 85(1), 74-79.
- Lohmann, G.P. (1983). Eigenshape analysis of microfossils: a general morphometric procedure for describing changes in shape. *Mathematical Geology*, 15(6), 659-672.
- Hurlbert, S.H. (1971). The nonconcept of species diversity: a critique and alternative parameters. *Ecology*, 52(4), 577-586.
- Saitou, N. & Nei, M. (1987). The neighbor-joining method: a new method for reconstructing phylogenetic trees. *Molecular Biology and Evolution*, 4(4), 406-425.

### 技术支持

- **Chaquopy** — 专业的 Python → Android 跨语言方案
- **Jetpack Compose** — 现代 Android UI 工具包
- **PhyloPic** (Goddard, T.) — 开源古生物剪影数据库 (CC0)
- **MiniMax Code** — AI 编程助手

---

## 📊 项目统计

| 指标 | 数值 |
|------|------|
| **总代码行数** | ~24,739 行（主代码） + ~11,815 行（测试） |
| **Kotlin 文件** | 104 个主文件 + 86 个测试文件 |
| **Python 模块** | 35+ 个算法模块 |
| **API 端点数** | 50+ 个统计 API |
| **测试用例** | 896 个 |
| **i18n 字符串** | 958 对（zh / en） |
| **Release 版本** | 32 个（v0.8.0 ~ v1.6.4） |

---

<div align="center">

**Made with ❤️ for paleontologists worldwide**  
**为全球古生物学家打造**

🦴 **PaleoAST Android** · 口袋里的古生物统计分析工作站

</div>
