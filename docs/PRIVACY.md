# 隐私政策 · Privacy Policy · プライバシーポリシー · 개인정보 보호정책

**最后更新 / Last Updated / 最終更新 / 최종 업데이트: 2026-08-09**

---

> **TL;DR**: PaleoAST Android 完全离线运行，不收集任何数据，不上传任何信息，不申请任何网络权限。
>
> **Short version**: PaleoAST Android runs 100% offline, collects nothing, uploads nothing, requires no internet permission.
>
> **短い版**: PaleoAST Android は完全にオフラインで動作し、何も収集せず、何もアップロードせず、インターネット権限を要求しません。
>
> **요약**: PaleoAST Android는 100% 오프라인으로 실행되며, 어떤 데이터도 수집하지 않고, 어떤 정보도 업로드하지 않으며, 인터넷 권한을 요청하지 않습니다.

---

## 1. 数据收集 · Data Collection · データ収集 · 데이터 수집

**本应用不收集任何用户数据。**  
**This app does NOT collect any user data.**  
**本アプリは一切のユーザーデータを収集しません。**  
**이 앱은 어떤 사용자 데이터도 수집하지 않습니다.**

### ❌ 我们不收集 / We do NOT collect / 収集しないもの / 수집하지 않는 것

| 类别 | 描述 | 状态 |
|------|------|------|
| 个人身份信息 | 姓名、邮箱、电话、地址等 | ❌ 不收集 |
| 设备标识符 | IMEI、MAC 地址、设备序列号等 | ❌ 不收集 |
| 位置信息 | GPS 坐标、IP 定位、WiFi 定位等 | ❌ 不收集 |
| 使用行为 | 点击、滑动、停留时间、访问路径等 | ❌ 不收集 |
| 诊断数据 | 崩溃日志、性能数据、错误报告等 | ❌ 不收集 |
| 第三方分析 | Google Analytics、Firebase、Bugly 等 | ❌ 不使用 |

> **核心原则 / Core principle / 中核原則 / 핵심 원칙**: 所有数据分析均在用户设备本地完成，数据不会传输到任何远程服务器。All data analysis is performed locally on the user's device; data is never transmitted to any remote server.

---

## 2. 数据存储 · Data Storage · データ保存 · 데이터 저장

本应用在**设备本地**存储以下数据：

| 数据类型 | 存储位置 | 用户可控性 | 说明 |
|---------|---------|---------|------|
| 主题偏好 | Android DataStore | ✅ 可随时清除 | light / dark / system |
| 最近项目（≤5 个） | Android DataStore | ✅ 可随时清除 | 仅存文件路径，不存内容 |
| 用户导入文件 | 应用沙箱目录 | ✅ 可随时删除 | CSV / XLSX / TPS / Newick |
| 分析结果导出 | 应用沙箱目录 | ✅ 可随时删除 | CSV / HTML / PNG / PDF |
| PhyloPic 剪影缓存 | 应用沙箱目录 | ✅ 可随时清除 | ≤100MB LRU 缓存 |

**用户可通过以下方式清除全部数据：**
- 系统设置 → 应用 → PaleoAST → 清除数据
- 应用内设置 → PhyloPic 设置 → 清空缓存
- 卸载应用（自动清除所有沙箱数据）

> ⚠️ **数据主权 / Data sovereignty / データ主権 / 데이터 주권**: 用户对导入的所有数据拥有完整控制权。All imported data remains under the user's full control.

---

## 3. 网络权限 · Network Permissions · ネットワーク権限 · 네트워크 권한

### v1.6.0 之前（完全离线）

```
INTERNET ❌           → 不申请
INTERNET 权限 ❌     → 不申请
任何网络访问 ❌      → 不存在
```

### v1.6.0 起（仅 PhyloPic 可选）

```
INTERNET ✅          → 仅用于 PhyloPic 剪影（可选功能）
网络白名单 ✅        → 仅限 api.phylopic.org
不追踪 ✅            → 不上传任何分析数据
离线模式 ✅          → 用户可完全关闭网络权限
```

> 📌 **PhyloPic 是可选功能**：用户可在设置中关闭，不影响任何核心分析功能。即使授予了 INTERNET 权限，该权限也**仅用于**获取物种剪影，**绝不**用于其他目的。

---

## 4. 完整权限清单 · Full Permissions List · 権限一覧 · 전체 권한 목록

| 权限 | 是否使用 | 用途 |
|------|---------|------|
| `INTERNET` | ⚠️ 可选 | 仅 v1.6.0+ PhyloPic 剪影功能 |
| `ACCESS_NETWORK_STATE` | ⚠️ 可选 | 检测网络状态（用于 PhyloPic） |
| `READ_EXTERNAL_STORAGE` | ❌ | 不使用（仅用 SAF 应用沙箱）|
| `WRITE_EXTERNAL_STORAGE` | ❌ | 不使用 |
| `READ_MEDIA_IMAGES` | ❌ | 不使用 |
| `CAMERA` | ❌ | 不使用 |
| `LOCATION` | ❌ | 不使用 |
| `RECORD_AUDIO` | ❌ | 不使用 |
| `BLUETOOTH` | ❌ | 不使用 |
| `NFC` | ❌ | 不使用 |
| `BIOMETRIC` | ❌ | 不使用 |

---

## 5. 第三方组件 · Third-Party Components · サードパーティ · 서드파티 구성요소

本应用使用的所有第三方库：

| 组件 | 许可证 | 数据访问 | 说明 |
|------|--------|---------|------|
| Jetpack Compose | Apache 2.0 | ❌ 无 | UI 框架 |
| Material 3 | Apache 2.0 | ❌ 无 | 设计系统 |
| DataStore | Apache 2.0 | ❌ 无 | 本地偏好存储 |
| Chaquopy 17.0.0 | Commercial | ❌ 无 | Python 解释器（本地运行）|
| NumPy | BSD-3-Clause | ❌ 无 | 数值计算 |
| SciPy | BSD-3-Clause | ❌ 无 | 科学计算 |
| pandas | BSD-3-Clause | ❌ 无 | 数据处理 |
| scikit-learn | BSD-3-Clause | ❌ 无 | 机器学习 |
| OkHttp 4.12.0 | Apache 2.0 | ⚠️ 可选 | 仅用于 PhyloPic（v1.6.0+）|
| Coil | Apache 2.0 | ⚠️ 可选 | 仅用于 PhyloPic 图片加载 |
| PhyloPic API | CC0 | ⚠️ 可选 | 物种剪影（v1.6.0+）|

> 🔗 PhyloPic 剪影的版权归各上传者所有，详见 [PhyloPic License](https://www.phylopic.org/)。

---

## 6. 儿童隐私 · Children's Privacy · 子供のプライバシー · 아동의 개인정보

本应用不针对 13 岁以下儿童设计，也**不会故意收集**任何儿童的个人信息。如家长发现儿童在使用本应用，可放心：没有任何数据会被上传。

---

## 7. 安全建议 · Security Recommendations · セキュリティの推奨事項 · 보안 권장 사항

- **敏感研究数据**：建议在 Android 系统设置中为 PaleoAST 启用「应用锁定」或「内容隐藏」
- **设备更换**：卸载前通过「系统设置 → 应用 → PaleoAST → 清除数据」彻底清除
- **PhyloPic 缓存**：定期在应用内清空缓存，避免占用存储空间
- **分享文件**：导出 PNG/PDF 时注意文件内容是否包含敏感信息

---

## 8. 政策变更 · Policy Changes · ポリシー変更 · 정책 변경

本隐私政策的任何重大变更将在 GitHub Releases 和应用内更新说明中告知。**继续使用本应用即表示您接受更新后的政策。**

---

## 9. 联系我们 · Contact Us · お問い合わせ · 연락처

**GitHub Issues** (推荐 / Recommended / 推奨 / 권장):  
https://github.com/syxscott/PaleoAST_Android/issues

**电子邮件** (如需保密):  
请通过 GitHub Issues 询问后获取

---

## 10. 法律信息 · Legal Information · 法的事項 · 법적 고지

| 条款 | 说明 |
|------|------|
| **数据控制者** | PaleoAST Mobile Team |
| **数据处理地点** | 用户设备本地（不离开设备）|
| **适用法律** | GDPR / CCPA / 中国《个人信息保护法》均适用（因不收集任何数据，实质上无影响）|
| **数据保护官** | 通过 GitHub Issues 联系 |

---

<div align="center">

**你的数据永远属于你。**  
**Your data always belongs to you.**  
**あなたのデータは常にあなたのものである。**  
**당신의 데이터는 항상 당신의 것입니다.**

**完全离线 · 100% Offline · 完全にオフライン · 100% 오프라인**

</div>
