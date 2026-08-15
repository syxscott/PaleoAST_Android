# PhyloPic 真实剪影集成 — 设计文档 (v1.6.0)

## 目标
为 PaleoAST 增加 PhyloPic 真实生物剪影支持, 让系统发育树、形态学、宏演化等可视化有专业级图标.

## 现状
- 当前所有可视化用 emoji / 方块 / 圆点占位
- App 描述 100% 离线 (about_screen 的 home_subtitle: "古生物形态统计 · 100%% 离线")
- 无网络访问代码 (无 OkHttp / Retrofit / Ktor 依赖)

## 关键约束
- **版权**: PhyloPic 大多数剪影是 CC BY 3.0 / CC BY-SA 3.0 / 公共领域. 必须显示归属
- **离线优先**: 第一次联网下载, 之后本地缓存. 不强求永远联网
- **依赖**: 需要网络库 (建议 OkHttp + Kotlinx Serialization JSON)
- **存储**: SVG 文件 cache 到 `context.filesDir/phylopic/`

## PhyloPic API 概览 (v2.1+)
- Base URL: `https://api.phylopic.org/`
- 文档: http://api-docs.phylopic.org/v2/
- 关键端点:
  - `GET /nodes?filter_name={taxon}` — 按分类名搜索节点 (含 silhouette 关联)
  - `GET /nodes/{node_uuid}` — 获取节点详情
  - `GET /images/{image_uuid}` — 获取图像元数据 (含 contributor, license, SVG URL)
  - `GET /images/{image_uuid}/thumbnail?width=N` — 下载缩略图
  - `GET /contributor/{id}` — 贡献者信息

## 架构 (v1.6.0)

### 1. 数据层 `data/phylo/`
```
data/phylo/
├── PhyloPicRepository.kt          — 主入口: search(), getSilhouette(), getAttribution()
├── PhyloPicApi.kt                  — HTTP 客户端 (OkHttp) + JSON 解析
├── PhyloPicCache.kt                — 本地 cache: filesDir/phylopic/{uuid}.svg
├── PhyloPicConfig.kt               — 用户配置: enableNetwork, allowedLicenses, cacheSizeMB
└── models/
    ├── Node.kt                     — 节点数据 (uuid, name, taxonRank, ...)
    ├── SilhouetteImage.kt          — 剪影数据 (uuid, svgUrl, contributor, license, ...)
    └── Attribution.kt              — 归属显示 (authorName, license, url)
```

### 2. UI 集成
- 在 NewickCladogram 旁边增加"添加剪影"按钮
- 剪影 SVG 渲染: 用 `androidx.core:core-ktx` 的 `SvgDrawable` 或 `Coil` 的 SvgDecoder
- 树节点: 可选显示剪影 (替代 emoji)
- 归属显示: 长按节点弹出 attribution 卡片

### 3. 配置面板
- Settings → 高级 → PhyloPic
  - 开关: 启用网络下载 (默认 ON, 但 App 仍可离线工作)
  - 许可筛选: CC BY 3.0 / CC BY-SA 3.0 / CC0 / Public Domain (默认全选, 用户可禁)
  - 缓存管理: 清空本地 cache
  - 配额显示: 本地缓存 X / 100 MB

### 4. 测试
- `PhyloPicRepositoryTest`: mock HTTP 响应, 验证 JSON 解析 + cache
- `PhyloPicCacheTest`: 文件系统读写, 命名空间, 失效策略
- `AttributionTest`: 各种 license 字符串格式化

## 网络架构 (依赖更新)
```kotlin
// libs.versions.toml 新增:
okhttp = "4.12.0"
okhttp-bom = "4.12.0"
kotlinx-serialization = "1.6.0"

// build.gradle.kts:
implementation("com.squareup.okhttp3:okhttp:4.12.0")
implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.0")
```

## 离线策略
- **第一次**: 用户点"下载剪影"按钮 → 调 API → 存本地
- **第二次**: 直接从本地 cache 读, 0 网络调用
- **未联网**: 显示占位 (emoji) + "需联网才能下载剪影" 提示
- **不破坏"离线"声明**: App 仍 100% 可用, 网络下载是**可选增强**

## 版权合规
- 每个剪影显示 attribution card (作者 + 许可)
- 在 About 屏幕加 "PhyloPic" 致谢段
- 严格只下载 CC 协议许可的 (PhyloPic API 自带 license 字段, 强制筛选)
- 永远缓存 license 信息 (脱离网络也能证明合规)

## 实施步骤 (估 2 周)
1. ✅ 设计文档 (本文)
2. 添加 OkHttp + kotlinx-serialization 依赖 (1h)
3. PhyloPicApi: HTTP 客户端 + JSON 解析 (4h)
4. PhyloPicRepository: search + getSilhouette + getAttribution (4h)
5. PhyloPicCache: 本地文件 cache (2h)
6. UI: 在 NewickCladogram 加剪影选择 (8h)
7. SVG 渲染: 用 Coil SvgDecoder (4h)
8. Settings 面板: 配置项 (4h)
9. About 致谢 (1h)
10. 测试: 3 个测试类覆盖 (6h)
11. 真实联调 (2h)

## 风险
- **网络延迟**: 首次下载可能 1-3s, 用 loading indicator
- **API 限流**: PhyloPic 公开 API 限流 60 req/min, 加指数退避
- **作者信息缺失**: 个别剪影只有 license 无 contributor, 跳过显示
- **SVG 复杂度**: 大剪影可能 100+KB, 用简化版 (单色 SVG 渲染)

## 长期演进
- v1.7+ 加 ML 推断剪影 (基于 taxon name 自动选)
- v1.8+ 加 3D 模型支持 (PhyloPic GLB / glTF 格式)
- v2.0+ 离线 bundle 模式 (App 打包 1000+ 常见生物剪影, 0 联网)
