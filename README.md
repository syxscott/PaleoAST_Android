# PaleoAST Android

> **古生物统计分析 · 移动版**
> 把 Python 版 PaleoAST 的核心算法 (PCA / PCoA / NMDS / Diversity / GPA / UPGMA / FBD / EFA / SIMPER / SHE / Ripley K / Spectral / Imputation 等 **50+ 种**) 通过 **Chaquopy** 嵌入到 Android 原生 App.
> 用 Kotlin + Jetpack Compose + Material 3 重写 UI, 在手机上完成科研级古生物统计分析.
> **与 desktop PaleoAST 100% 算法对齐** ✅

![version](https://img.shields.io/badge/version-0.8.0-teal) ![min SDK](https://img.shields.io/badge/min%20SDK-24-amber) ![target SDK](https://img.shields.io/badge/target%20SDK-34-blue) ![Python](https://img.shields.io/badge/Python-3.10-success) ![Chaquopy](https://img.shields.io/badge/Chaquopy-17.0.0-informational) ![API](https://img.shields.io/badge/API%20count-50+-informational)

---

## ✨ 主要功能

### 多元统计 (7)
- **PCA** 主成分分析 (95% 置信椭圆 + 加载向量)
- **PCoA** 主坐标分析 (Bray-Curtis / Euclidean / Jaccard)
- **NMDS** 非度量多维标度 (Stress 评估)
- **ANOSIM** Clarke 1993
- **PERMANOVA** Anderson 2001
- **CCA** ter Braak 1986
- **LDA** Fisher 1936

### 高级多元 (5)
- **SIMPER** Clarke 1993 (组间贡献物种)
- **Univariate** 描述 / t 检验 / ANOVA / Kruskal / 正态性
- **Spectral** Lomb-Scargle 周期图 (真实现)
- **Ripley K** 空间点格局
- **Rose Diagram** 方向统计分箱

### 形态测量 (5)
- **2D / 3D GPA** 普氏分析 (3D 三平面投影)
- **Allometry** 异速生长 (R², F 检验, 等生长 p)
- **EFA** 椭圆傅里叶 (Kuhl & Giardina 1982)
- **Eigenshape** 特征形状 (Lohmann 1983)
- **Relative Warps** 相对扭曲 (Bookstein 1991)

### 生态学 (3)
- **多样性指数** Shannon / Simpson / Chao1 / Fisher / Pielou / Margalef
- **Beta 多样性分解** Baselga 2012
- **SHE 分析** Buzas & Hayek 1998
- **Abundance Models** 4 分布拟合 + AIC (log-normal / geometric / broken-stick / log-series)
- **零模型 C-score** Stone & Roberts 1990

### 系统发育 (5)
- **UPGMA / NJ** 距离法建树
- **Newick 解析** (真递归下降)
- **PIC** Felsenstein 1985
- **Blomberg K** 谱系信号
- **Ancestral States** BM/OU 重建
- **Phylo ANOVA** Garland 1993

### 地层学 (4)
- **CONISS** 约束增量聚类 (Grimm 1987)
- **同位素** δ¹³C / δ¹⁸O + Excursion
- **方向统计** Circular mean + Rayleigh
- **灭绝 CI** Marshall 1990
- **马尔可夫链**

### 宏演化 (3)
- **群组存活** Foote 边界交叉法
- **多样性动态** Exponential / Logistic
- **FBD** Fossilized Birth-Death

### 数据预处理 (4)
- **Imputation** mean / median / KNN / remove
- **Transform** log / sqrt / zscore / hellinger / wisconsin / boxcox
- **Subset** 行/列切片
- **Missing Summary** 缺失值统计

### 工程
- **CSV / HTML / PNG 导出**
- **DataStore 主题持久化**
- **95% 置信椭圆** (按组)
- **PCA 加载箭头** biplot
- **Compose GraphicsLayer 抓图导出 PNG**

---

## 📱 系统要求

| 项目 | 要求 |
|---|---|
| 最低 Android 版本 | 7.0 (API 24) |
| 推荐 Android 版本 | 13+ (API 33+) |
| 架构 | arm64-v8a, armeabi-v7a, x86_64 |
| 存储 | ~80 MB (安装后) |
| RAM | 4 GB+ (Python 内核 + 数值计算) |

---

## 🏗️ 架构

```
┌─────────────────────────────────────────────┐
│  Jetpack Compose UI (Material 3)           │ ← 屏幕 (10 个) + 组件
├─────────────────────────────────────────────┤
│  Kotlin Repository / ViewModel              │ ← 类型安全包装
├─────────────────────────────────────────────┤
│  Chaquopy Bridge (Python.getInstance)      │ ← 跨语言 RPC
├─────────────────────────────────────────────┤
│  Python 算法层 (paleoast.*)                 │ ← 35+ 模块, 24+ API
│  - statistics (PCA, PCoA, NMDS, ...)        │
│  - ecology (diversity, beta, null_models)   │
│  - macroevolution (cohort, FBD, ...)        │
│  - phylogenetics (UPGMA, NJ, PIC, ...)      │
│  - morphometrics (GPA, allometry, ...)      │
│  - stratigraphy (CONISS, isotope, ...)      │
└─────────────────────────────────────────────┘
```

**关键设计:**
- **Chaquopy 17.0.0** —— 用预编译 wheel, 不需要 host Python 构建
- **AGP 9.3.1 + Kotlin 2.0.21 + Compose BOM 2024.10.01**
- **Material 3 + Amber/Teal 双色板** —— 学术风格但不死板
- **NavigationBar (手机) / NavigationRail (平板)** —— WindowSizeClass 自适应

---

## 📂 目录结构

```
PaleoAST_Android/
├── app/
│   ├── src/main/
│   │   ├── java/com/paleoast/android/
│   │   │   ├── PaleoASTApp.kt          (Application)
│   │   │   ├── MainActivity.kt         (主题 + 启动屏)
│   │   │   ├── bridge/PaleoPython.kt   (Chaquopy 桥接)
│   │   │   ├── data/                   (Repository + Models)
│   │   │   └── ui/
│   │   │       ├── PaleoASTApp.kt      (根 Composable)
│   │   │       ├── components/         (复用组件: ScatterPlot, ErrorBoundary...)
│   │   │       ├── screens/            (10 个屏幕)
│   │   │       └── theme/              (Color / Theme / Type)
│   │   ├── python/paleoast/            (Python 算法层)
│   │   └── res/                        (资源)
│   ├── requirements.txt                (numpy / scipy / pandas / scikit-learn)
│   ├── build.gradle.kts
│   └── proguard-rules.pro
├── keystore/release.jks                 (D 盘正式签名)
├── docs/
│   ├── README.md
│   ├── CHANGELOG.md
│   └── PRIVACY.md
└── local.properties                     (含 PALEOAST_* 签名配置, 不入 git)
```

---

## 🚀 构建

### 准备环境
1. **JDK 17+** (已用 jdk-25 测试)
2. **Android SDK 34** + build-tools 36.0.0
3. **Chaquopy 17.0.0** (Gradle 插件自动下载预编译 wheel)

### 命令
```bash
# Debug APK
.\gradlew.bat :app:assembleDebug

# Release APK + AAB
.\gradlew.bat :app:assembleRelease :app:bundleRelease
```

### 签名
本项目用 `keystore/release.jks` 自签 (CN=PaleoAST), 配置在 `local.properties`:
```
PALEOAST_KEYSTORE_FILE=keystore/release.jks
PALEOAST_KEYSTORE_PASSWORD=...
PALEOAST_KEY_ALIAS=paleoast
PALEOAST_KEY_PASSWORD=...
```
上 Google Play 之前请替换为你自己的 keystore.

---

## 🧪 测试

### PC 端 (Python 算法层)
```bash
# 45 个 API 完整测试
pytest app/src/test/test_paleoast_api_pytest.py -v
```
**当前结果: 45/45 全部通过 ✅**

### Android 端 (Kotlin)
```bash
.\gradlew.bat :app:testDebugUnitTest
```
**当前结果: 15/15 全部通过 ✅**

### Lint
```bash
.\gradlew.bat :app:lintDebug
```
**当前结果: 0 errors ✅**

---

## 📦 产物

| 文件 | 大小 | 说明 |
|---|---|---|
| `PaleoAST-release-v0.4.0.apk` | ~39 MB | Release APK, R8 + 真签名 |
| `PaleoAST-release-v0.4.0.aab` | ~26 MB | Google Play 上传包 |
| `PaleoAST-debug-v0.x.x.apk` | ~57 MB | Debug APK |

---

## 🔧 已知限制

- **没有 matplotlib** —— Android 上用 Compose Canvas 替代, PNG 导出通过 `GraphicsLayer` 实现
- **3D GPA** —— 用 XY/XZ/YZ 三个 2D 投影代替真正 3D 旋转 (省 GL 依赖)
- **TPS** —— 暂未开放 (需要实时交互)
- **biopython** —— 可选, 缺失时 UPGMA/NJ 用自带 Newick 解析

---

## 📄 许可

Apache License 2.0
