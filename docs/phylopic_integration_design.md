# PhyloPic 真实剪影集成 · 设计文档
# PhyloPic Silhouette Integration · Design Document
# PhyloPic シルエット統合 · 設計文書

**版本 / Version / バージョン: v1.6.0**  
**状态 / Status: ✅ 已实现 / Implemented / 実装済み**  
**最后更新 / Last Updated / 最終更新: 2026-08-16**

---

## 1. 目标 · Objectives · 目標

为 PaleoAST 增加 **PhyloPic 真实生物剪影**支持，让系统发育树、形态测量学、地层学等可视化拥有专业级古生物图标，实现从"emoji 占位"到"真实剪影"的质量跨越。

本设计的目标：
- 系统发育树 (NewickCladogram)：叶节点显示真实物种剪影
- 形态测量学 (MorphometricsScreen)：标志性古生物（鹦鹉螺 / 三叶虫 / 恐龙 / 鱼 / 植物叶片）剪影预览
- 数据视图 (DataViewScreen)：物种列表旁显示对应剪影
- 归属合规：所有剪影符合 CC 协议，来源可查

---

## 2. 设计约束 · Design Constraints · 設計制約

### 2.1 版权合规 (Copyright Compliance)

PhyloPic 上的剪影遵循多种许可证：

| 许可证 | 归属要求 | 可用性 |
|--------|---------|--------|
| **CC0** (Public Domain) | 无需归属 | ✅ 最宽松 |
| **CC BY 3.0** | 必须显示作者名 | ✅ 可用 |
| **CC BY-SA 3.0** | 必须显示作者名 + 相同方式分享 | ✅ 可用 |
| **All Rights Reserved** | 禁止使用 | ❌ 排除 |

> ⚠️ **实现策略**：API 响应中的 `license` 字段强制筛选，**只保留 CC0 / CC BY / CC BY-SA** 三类。All Rights Reserved 的剪影永不下载。

### 2.2 离线优先 (Offline-First)

```
用户操作      网络状态     行为
─────────────────────────────────────────────
首次打开树    有网        下载剪影 → 缓存 → 显示 + 归属
再次打开树    有网        直接读缓存 (0 网络请求)
打开树        无网        显示占位图形 + Toast 提示"需联网下载剪影"
用户关闭开关  任意        完全不触发任何网络请求
```

> 📌 **"100% 离线"声明保持有效**：App 的核心分析功能（PCA / PCoA / NMDS 等）始终完全离线运行。PhyloPic 是**可选增强功能**，关闭后 App 功能零损失。

### 2.3 存储限制 (Storage Limit)

- **缓存上限**：100MB（`PhyloPicCache.enforceSizeLimit()` LRU 驱逐）
- **触发阈值**：90% 容量时开始驱逐最旧文件
- **存储位置**：`context.filesDir/phylopic/`（应用沙箱，安全）
- **格式**：SVG（PhyloPic 原格式）或 PNG thumbnail（`/images/{uuid}/thumbnail?width=512`）

---

## 3. PhyloPic API v2.1 参考

### 3.1 端点总览

| 方法 | 端点 | 用途 |
|------|------|------|
| GET | `/nodes?filter_name={taxon}` | 按分类名搜索节点（返回 `nodeUUID` 列表）|
| GET | `/nodes/{nodeUUID}` | 获取节点详情（包含 `silhouettes[]` UUID 列表）|
| GET | `/images/{imageUUID}` | 获取图像元数据（SVG URL、作者、许可证）|
| GET | `/images/{imageUUID}/thumbnail?width=512` | 下载 PNG 缩略图（推荐使用）|
| GET | `/contributors/{id}` | 获取贡献者信息 |

### 3.2 API 调用流程

```
 Taxon Name (e.g. "Tyrannosaurus")
         │
         ▼
  GET /nodes?filter_name="Tyrannosaurus"
         │
         ▼
  拿到 nodeUUID
         │
         ▼
  GET /nodes/{nodeUUID}
         │
         ▼
  拿到 silhouettes[] (UUID 列表, 取第一个)
         │
         ▼
  GET /images/{imageUUID}/thumbnail?width=512
         │
         ▼
  返回 PNG → 缓存到本地 → 显示
```

### 3.3 关键数据结构

```kotlin
// Node.kt
data class Node(
    val uuid: String,           // 节点 UUID（≠ image UUID）
    val name: String,           // 分类名称
    val rank: String?,         // "genus", "family", "species"...
    val silhouettes: List<String>  // imageUUID 列表（核心字段）
)

// SilhouetteImage.kt
data class SilhouetteImage(
    val uuid: String,           // 图像 UUID（用于 /images/{uuid}/thumbnail）
    val svgUrl: String?,        // 原始 SVG URL（可选）
    val thumbnailUrl: String,    // PNG 缩略图 URL
    val contributor: Contributor?,
    val license: String,         // "CC0", "CC BY 3.0", ...
    val permalink: String
)

// Attribution.kt
data class Attribution(
    val authorName: String,
    val license: String,
    val licenseUrl: String,
    val sourceUrl: String,
    val sourceName: String = "PhyloPic"
)
```

---

## 4. 架构设计 · Architecture

### 4.1 数据层 (Data Layer)

```
data/phylo/
├── PhyloPicApi.kt                  # OkHttp HTTP 客户端 + kotlinx-serialization
├── PhyloPicRepository.kt           # 主入口: searchByName(), getSilhouette(), getAttribution()
├── PhyloPicCache.kt               # LRU 文件缓存 (≤100MB, synchronized)
└── models/
    ├── Node.kt                    # 节点数据模型
    ├── SilhouetteImage.kt         # 剪影图像数据
    └── Attribution.kt             # 归属信息数据
```

### 4.2 UI 组件

```
ui/components/
└── PhyloPicIcon.kt               # PhyloPicIcon(taxonName, size, modifier)
                                   # PhyloPicLeafStrip(leafNames, modifier)
```

**`PhyloPicIcon` 三层 fallback 策略：**

```
1. 尝试联网获取真实剪影
   ↓ 失败（网络错误 / API 404）
2. 使用内置标志性古生物剪影
   (ammonite / trilobite / dinosaur / fish / leaf)
   ↓ 特定分类名匹配
3. 使用按首字母着色 + taxon name 首字母的占位符
   (灰色圆角矩形 + 大写字母)
```

### 4.3 配置面板

用户可通过设置控制 PhyloPic 行为：

| 设置项 | 类型 | 默认值 | 说明 |
|-------|------|--------|------|
| 启用网络下载 | Toggle | ON | 关闭后完全无网络请求 |
| 许可证白名单 | Multi-select | 全选 | 可排除 CC BY-SA（需相同方式分享）|
| 缓存大小上限 | Slider | 100MB | 实际有效值: 50 / 100 / 200 MB |
| 清空缓存 | Button | — | 立即删除所有缓存文件 |
| 当前缓存使用量 | Info | — | 显示已用空间 / 上限 |

---

## 5. 依赖更新 · Dependency Updates

```kotlin
// build.gradle.kts
dependencies {
    // 网络
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // JSON
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.0")

    // 图片加载
    implementation("io.coil-kt:coil-compose:2.5.0")
    implementation("io.coil-kt:coil-svg:2.5.0")

    // Android manifest
    // AndroidManifest.xml 添加:
    // <uses-permission android:name="android.permission.INTERNET" />
    // <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    // <network-security-config> 仅允许 api.phylopic.org
}
```

---

## 6. 版权合规实现

### 6.1 归属显示卡片 (AttributionCard)

```kotlin
@Composable
fun AttributionCard(attribution: Attribution) {
    Card(modifier = Modifier.padding(8.dp)) {
        Column {
            Text("Silhouette: ${attribution.authorName}",
                 style = MaterialTheme.typography.bodySmall)
            Text("License: ${attribution.license}",
                 style = MaterialTheme.typography.bodySmall)
            Text("Source: PhyloPic",
                 style = MaterialTheme.typography.bodySmall,
                 modifier = Modifier.clickable {
                     // 打开 attribution.sourceUrl
                 })
        }
    }
}
```

### 6.2 About 屏幕致谢

在 AboutScreen 添加 PhyloPic 致谢段，说明剪影来源和许可证要求。

---

## 7. 测试覆盖 · Test Coverage

| 测试类 | 覆盖场景 | 状态 |
|--------|---------|------|
| `PhyloPicRepositoryTest` | API 响应解析、404 处理、超时、Cache hit | ✅ |
| `PhyloPicCacheTest` | 缓存写入、读取、LRU 驱逐、大小限制 | ✅ |
| `AttributionTest` | CC0 / CC BY / CC BY-SA 格式化 | ✅ |
| `SilhouetteImageTest` | JSON 解析、UUID 验证 | ✅ |

---

## 8. 已知问题与风险

| 风险 | 影响 | 缓解措施 |
|------|------|---------|
| API 限流 (60 req/min) | 高频切换树时触发 429 | 指数退避 + 缓存命中 |
| 网络延迟 (1-3s) | 首次加载慢 | 显示骨架屏 + CircularProgressIndicator |
| 剪影缺失 | 部分罕见物种无剪影 | 三层 fallback 保证始终有图 |
| SVG 渲染 | Coil SVG decoder 不支持复杂 SVG | 使用 PNG thumbnail 而非 SVG |
| 缓存污染 | 大文件撑爆存储 | 90% 阈值触发 LRU 驱逐 |

---

## 9. 长期演进路线图 · Long-term Roadmap

| 版本 | 功能 | 状态 |
|------|------|------|
| v1.6.0 | 基础 PhyloPic 集成（搜索 + 下载 + 缓存 + 归属）| ✅ 已完成 |
| v1.6.1 | 多节点剪影支持（树内部节点也显示剪影）| 🔜 待做 |
| v1.7.0 | ML 自动推断剪影（无手动选择）| 📋 规划中 |
| v1.8.0 | 3D 模型支持（PhyloPic GLB/glTF）| 📋 规划中 |
| v2.0.0 | 离线剪影包（App 打包 1000+ 常见生物，0 联网）| 📋 规划中 |

---

## 10. 实施记录 · Implementation Log

| 日期 | 版本 | 变更 |
|------|------|------|
| 2026-08-16 | v1.6.0 | 基础集成完成 |
| 2026-08-16 | v1.6.3 | **P0 Bug Fix**: nodeUuid → imageUuid 混用问题（PhyloPic 自 v1.6.0 从未显示过真剪影）|

> ⚠️ **重要 Bug（已修复）**: v1.6.0 ~ v1.6.2 中，`PhyloPicIcon.kt` 使用 `node.uuid`（节点 UUID）直接传给 `/images/{uuid}/thumbnail` 接口，导致 100% 404 错误。真正的 image UUID 需要通过 `GET /nodes/{nodeUUID}` 获取 `silhouettes[0]` 字段。本 Bug 已随 v1.6.3 修复。
