# 隐私政策 (Privacy Policy)

**最后更新: 2026-08-09**

PaleoAST Android (以下简称"本应用") 由 PaleoAST Mobile Team 开发, 是一款古生物统计分析工具. 本应用严格保护用户隐私, 现将隐私相关事项说明如下:

## 1. 数据收集

**本应用不收集任何用户数据.**

- ❌ 不收集个人身份信息 (姓名, 邮箱, 电话等)
- ❌ 不收集位置信息
- ❌ 不收集设备唯一标识符
- ❌ 不收集使用统计 / 行为数据
- ❌ 不使用任何第三方分析 SDK (Google Analytics, Firebase, Bugly 等)
- ❌ 不上传任何数据到云端

**所有数据均保存在本机, 不会自动传输到任何远程服务器.**

## 2. 数据存储

本应用在设备本地存储以下数据:
- **用户偏好** (主题: light / dark / system) — 存于 Android DataStore
- **用户最近项目路径** (最多 5 个) — 存于 Android DataStore
- **用户导入的数据文件** (CSV / Excel / TPS / Newick) — 存于应用沙箱目录
- **用户导出的分析结果** (CSV / HTML / PNG) — 存于应用沙箱目录

**所有数据仅在用户主动操作时产生, 用户可随时通过系统设置清除应用数据来删除全部内容.**

## 3. 网络访问

**本应用不需要任何网络权限, 也不会发起任何网络请求.**

- 不需要 INTERNET 权限
- 不需要 ACCESS_NETWORK_STATE 权限
- 不需要任何其他网络相关权限

如发现应用有意外的网络行为, 请视为安全漏洞向我们报告.

## 4. 权限说明

| 权限 | 是否使用 | 用途 |
|---|---|---|
| INTERNET | ❌ | 不使用 |
| READ_EXTERNAL_STORAGE | ❌ | 不使用 (仅用应用沙箱) |
| WRITE_EXTERNAL_STORAGE | ❌ | 不使用 |
| CAMERA | ❌ | 不使用 |
| LOCATION | ❌ | 不使用 |
| RECORD_AUDIO | ❌ | 不使用 |

## 5. 第三方依赖

本应用依赖的开源库, 仅用于本地功能实现, **不向任何远程地址发送数据**:
- Jetpack Compose (Apache 2.0)
- AndroidX DataStore (Apache 2.0)
- Chaquopy (MIT) — 嵌入式 Python 解释器
- numpy / scipy / pandas / scikit-learn (BSD) — Python 数值库

## 6. 儿童隐私

本应用不针对 13 岁以下儿童, 也不会故意收集儿童信息.

## 7. 政策变更

如本隐私政策有重大变更, 我们会在应用更新说明中明确告知. 用户继续使用本应用即视为接受变更后的政策.

## 8. 联系我们

如有隐私相关问题, 请通过 GitHub Issues 联系:
https://github.com/MiniMax/PaleoAST_Android/issues

---

**本应用完全本地化运行, 你的数据永远属于你.**
