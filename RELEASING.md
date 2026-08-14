# Release Checklist · PaleoAST Android

每次发版前对照这份清单, 避免漏项.

## 1. 编译环境

- [ ] JDK 17+ (推荐 JDK 25, 已验证)
- [ ] Android SDK 34, build-tools 34.0.0
- [ ] Python 3.10 (仅 PC 端, Android 端用 Chaquopy 内置)
- [ ] Gradle 9.5.0 (用项目自带的 wrapper, 不要全局 gradle)

## 2. 代码

- [ ] `app/build.gradle.kts` 里 `versionCode` +1, `versionName` 升级 (SemVer)
- [ ] `docs/CHANGELOG.md` 加新版本条目, 写清改了什么
- [ ] `README.md` 更新"当前版本"和"已实现功能"
- [ ] **绝对** 不在产品代码里写 TODO / FIXME / "Phase X 完善"

## 3. 测试

- [ ] Android JUnit `gradlew :app:testDebugUnitTest` — 62/62 通过
- [ ] PC pytest `pytest app/src/test/test_paleoast_api_pytest.py` — 45/45 通过
- [ ] PC pytest `pytest app/src/test/test_algo_correctness.py` — 23/23 通过
- [ ] PC pytest `pytest app/src/test/test_new_13_apis.py` — 15/15 通过
- [ ] PC pytest `pytest app/src/test/test_all_19_apis.py` — 24/24 通过

## 4. Lint (必须 0 errors / 0 warnings)

- [ ] `gradlew :app:lintDebug` — 0 / 0 / 0
- [ ] `gradlew :app:lintVitalRelease` — 0 / 0 / 0 (release 强制 lint)

## 5. 构建

- [ ] `gradlew :app:assembleRelease` 成功
- [ ] APK 大小 < 50 MB (当前 39.24 MB)
- [ ] APK 包含 3 个 ABI: arm64-v8a / armeabi-v7a / x86_64
- [ ] APK 已用 v2 签名 (keystore 在 `keystore/release.jks`)

## 6. 产物

- [ ] `app/build/outputs/apk/release/app-release.apk` 复制到根目录 `PaleoAST-release-vX.Y.Z.apk`
- [ ] `app/build/outputs/bundle/release/app-release.aab` 复制到根目录 `PaleoAST-release-vX.Y.Z.aab` (Play Store 上架用)
- [ ] R8 mapping 保留: `app/build/outputs/mapping/release/mapping.txt` (反混淆用, 上传 Play Console)

## 7. 文档

- [ ] `docs/CHANGELOG.md` 新版本条目
- [ ] `docs/PRIVACY.md` 是最新的 (100% 离线承诺不变)
- [ ] `README.md` 反映当前功能

## 8. 安全检查

- [ ] `AndroidManifest.xml` 没有 `android:debuggable="true"` 在 release
- [ ] 没有 `INTERNET` 权限 (100% 离线)
- [ ] `network_security_config.xml` 禁止 cleartext
- [ ] ProGuard 规则覆盖了所有 com.paleoast.android.** 类
- [ ] Chaquopy keep 规则不缺失 (`-keep class com.chaquo.python.**`)

## 9. 性能

- [ ] APK 启动 < 2s (实测)
- [ ] Python 冷启动 < 3s (首次 `paleoast_api.pca_run` 触发 import 较慢)
- [ ] 没有 StrictMode 违规 (Debug build 检测)
- [ ] 没有主线程 IO (用 Dispatchers.IO 跑 Python 调用)

## 10. 用户体验

- [ ] 启动屏 (SplashScreen) 平滑过渡
- [ ] 暗色模式自动跟随系统
- [ ] 平板布局自适应 (NavigationRail)
- [ ] 没有"程序崩溃"对话框 (用 ErrorBoundary 替代)
- [ ] 重试按钮在所有错误状态显示
- [ ] 没有"加载中"卡死 (LoadingState 始终可见)

## 11. 上架前 (如果发 Play Store)

- [ ] 应用截图 (手机 6.7" 至少 4 张)
- [ ] 应用图标 512x512 (PNG, 透明)
- [ ] 宣传图 1024x500
- [ ] 应用描述 (短 80 字 + 长 4000 字)
- [ ] 隐私政策 URL (host 在 GitHub Pages)
- [ ] 内容分级问卷 (IARC)
- [ ] 目标 API 等级: 33+ (Play Store 强制)
- [ ] 数据安全表单 (声明无数据收集)

---

## 自动化

未来可以加 GitHub Actions:
- [ ] push to main → 自动跑 testDebugUnitTest + lintDebug
- [ ] tag v* → 自动跑 assembleRelease + 上传 artifact
- [ ] 每周定时跑 PC pytest (检测 scipy / numpy 升级破坏)
