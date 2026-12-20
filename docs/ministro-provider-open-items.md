# Ministro Provider 未确认项

> 状态：待确认
> 关联规划：`/home/gzleo/.opencode/plan/ministro-provider-plan.md`
> 基线：KDE/ministro `unstable`，Ministro 10.6（versionCode 16）

---

## 已确认的决策（上下文）

- Provider 按 ABI 拆分，不发布 universal Provider；Manager 保持 universal，不做 ABI 拆分；
- Manager 与所有 Provider 使用同一签名密钥；
- Provider 的 targetSdk 为 24；minSdk 为 Qt 5 = 21、Qt 6 = 23；
- 16 KB：优先 NDK r28+；本机只有 r26b，需加链接参数并重建 Qt 库；
- 签名：v1+v2（建议 +v3）；targetSdk 30+ 必须 v2+；当前 `build.sh` 仅 v1；
- Qt 版本：同时支持 Qt 5 和 Qt 6；最低版本为 Qt 5.12、Qt 6.7；多个 minor 可共存；
- Manager 增加启动器 UI 入口；
- 索引与 Provider APK 放在当前仓库的 `provider-index` release；
- 索引格式为 JSON，字段使用下划线；旧 XML 仓库格式仅保留给 legacy 模式；
- Provider 不带 service 或任何组件，元数据放在 `assets/qt_provider.json`；
- Qt C++ 插件无需复制：Android 上 Qt 5.15/6.8 都扁平扫描 `QT_PLUGIN_PATH`，只匹配 `libplugins_<category>_*.so`；插件必须与 Qt 同版本；QML 模块另说；
- Provider APK 必须携带 `.so`（`jniLibs`），安装时由系统解压到 `nativeLibraryDir`；
- Native 层：Provider 只提供 `lib/<abi>/*.so`；`dex.path` 为空；共享的 Java 库只在编译期作为 AAR/JAR 依赖，运行时不做 jar/dex 共享；Qt 的 Java 胶水代码仍由每个 Qt App 自带；
- Provider 必须设置 `android:extractNativeLibs="true"`（或 `jniLibs.useLegacyPackaging=true`）；这是官方 `<application>` 属性，`false` 时 `.so` 留在 APK 内且 `nativeLibraryDir` 可能为空；
- 不要求读取 Provider 的 APK 元数据：`nativeLibraryDir` 由 PackageManager 提供，库列表可扫描，依赖顺序放索引；
- `assets/qt_provider.json` / manifest meta-data 均为可选项；
- 无组件的 Provider APK 允许安装，安装后需验证 `nativeLibraryDir` 中有 `.so`；
- Provider 发现：Manager 使用 `QUERY_ALL_PACKAGES`（Provider 与 Qt App 不需要）；不使用静态列表；
- 不使用独立索引签名，以 APK 签名 + manifest 元数据交叉校验；
- Provider 包名：`org.kde.ministro.provider.qt<major>_<minor>`；
- 不使用映射表，包名由 major/minor 直接推导；
- `versionCode = base * 10 + abi`，其中
  `base = major*1_000_000 + minor*10_000 + patch*100 + revision`。

---

## 未确认项

| ID | 类别 | 未确认项 | 候选方案 | 影响 | 优先级 |
|---|---|---|---|---|---|
| U-01 | Provider 发现 | 已定：Manager 使用 `QUERY_ALL_PACKAGES` | - | normal permission，无运行时弹窗；Play 分发需声明并审核 | 已定 |
| U-02 | Qt 6 | Qt 6 loader 如何改造 | patch `parseNativeLibrariesDir()` / 反射设置 `m_nativeLibrariesDir` / 重编 Qt Android jar | Qt 6.8 已有 unbundled 路径，改造量小；是否重编 Qt | P0 |
| U-03 | 插件 | 已定：插件直接放 Provider 的 `jniLibs`，`QT_PLUGIN_PATH` 指向 `nativeLibraryDir` | - | Android 上 Qt 5.15/6.8 都扁平扫描，只匹配 `libplugins_<category>_*.so`；QML 模块另说 | 已定 |
| U-04 | SDK 级别 | 已定：targetSdk 24；minSdk Qt 5 = 21、Qt 6 = 23 | - | Android 14+ 安装下限 23，Android 15/16/17 为 24；Play 要求 36 | 已定 |
| U-05 | ABI | 已定：Manager 保持 universal | - | Provider 仍按 ABI 拆分 | 已定 |
| U-06 | 16 KB | 已定：优先 NDK r28+（实现待做） | r28+ / r27 加参数 / r26b 加参数 | 本机只有 r18b/r26b；Qt 库需重建 | 已定 |
| U-07 | 签名 | 已定：v1+v2（建议 +v3）（实现待做） | apksig 自定义入口 / 真 apksigner | targetSdk 30+ 必须 v2+；当前 build.sh 仅 v1 | 已定 |
| U-08 | Legacy | 旧模式切换条件 | API < 28 / 仓库无 Provider / 用户强制开关 | 旧 Android 行为与回归范围 | P1 |
| U-09 | Provider 内容 | 已定：只提供 native `.so`，`dex.path` 为空；Java 库仅编译期共享（AAR/JAR） | - | 运行时不共享 jar/dex，Qt 的 Java 胶水代码由每个 Qt App 自带 | 已定 |
| U-10 | 加载方式 | Qt 依赖如何解析 | 拓扑排序 `System.load` / `DT_RUNPATH=$ORIGIN` / 两者 | `DT_RUNPATH` + `${ORIGIN}` 从 API 24 起支持 | P1 |
| U-11 | Qt 版本 | 已定：Qt 5 最低 5.12、Qt 6 最低 6.7 | - | 多个 minor 共存，按 major.minor 精确匹配 | 已定 |
| U-12 | Manager | Manager 的 targetSdk 是否提升 | 保持 24 / 28 / 30+（需 v2 签名）/ 36（Play） | Android 15/16/17 安装下限 24；Play 2026-08 起要求 36 | P1 |
| U-13 | 索引 | 是否内置离线兜底索引 | 是（`assets/providers.json`）/ 否 | 首次启动、无网络场景 | P2 |
| U-14 | 索引 | JSON schema 是否最终版 | 当前下划线字段 / 增加 `min_manager_version` / 是否保留 `sha1` / 是否包含模块依赖顺序 | 向前兼容 | P2 |
| U-15 | UI | 启动器入口的界面范围 | 仅 Provider 列表 / 含仓库配置 / 合并 `MinistroConfigurationTool` | 用户使用方式 | P2 |
| U-16 | 分发 | 目标分发渠道 | Play / F-Droid / 侧载 / 企业设备 | 安装权限、索引托管、政策约束 | P2 |
| U-17 | 多用户 | 是否支持工作资料/多用户 | 是 / 否 | Provider 路径按用户变化 | P2 |
| U-18 | 发布 | `revision` 由谁维护 | 手工 / CI 自动生成 | versionCode 单调性 | P2 |
| U-19 | 下载 | 断点续传与校验算法 | SHA-1 兼容 / SHA-256 强制 | 下载可靠性 | P2 |
| U-20 | 配置工具 | 是否保留独立 `MinistroConfigurationTool` APK | 保留 / 合并进 Manager | 维护成本 | P2 |

---

## 最优先需要确认的五项

1. **U-02** Qt 6 loader 改造方式；
2. **U-08** 旧模式切换条件；
3. **U-10** 依赖顺序来源；
4. **U-12** Manager 的 targetSdk；
5. **U-14** JSON schema 最终字段。

这五项确定后，Provider APK 和 Manager 的模块划分就可以定稿。

---

## 下一步

- 逐项确认后，把结果同步回规划文档；
- 对 U-01 先做最小 PoC：在 `QUERY_ALL_PACKAGES` 下列出 Provider，用 `nativeLibraryDir` 扫描 `.so`，不读 APK 内部元数据；
- 安装一个无组件的 Provider APK，确认 `nativeLibraryDir` 中存在对应 ABI 的 `.so`（要求 `extractNativeLibs=true`）；
- 对 U-02 先验证 Qt 6 的 `parseNativeLibrariesDir()` patch 或反射设置 `m_nativeLibrariesDir`，再决定是否重编 Qt jar。

---

## 可复用的其他共享库示例

这些是候选，不属于当前 Qt Provider 的实现范围。共同点：只共享 native `.so`；Java 层仍只在编译期共享。

| 例子 | 共享内容 | 收益 | 主要风险 |
|---|---|---|---|
| FFmpeg | `libavcodec`、`libavformat`、`libavutil`、`libswscale` 等整套 | 高 | LGPL/GPL；各 `.so` 必须同版本；不宜在同一进程混用两个大版本 |
| Skia | `libskia.so` 及图形后端依赖 | 高 | C++ ABI 不稳定，必须与 App 构建时使用的 Skia 一致；不能依赖系统 Skia |
| SDL | `libSDL2.so` 或 `libSDL3.so` | 中 | SDL2/SDL3 必须分开；音频/输入后端与设备 API 相关 |
| ML | TensorFlow Lite、ONNX Runtime、llama.cpp、whisper.cpp 等推理运行时 | 高 | 运行时与模型格式版本必须匹配；delegate 配置要一致；模型文件不放 Provider |

---

## 网搜核对来源

- 包可见性 / `QUERY_ALL_PACKAGES`：`https://developer.android.com/training/package-visibility`
- Play 的 `QUERY_ALL_PACKAGES` 审核：`https://support.google.com/googleplay/android-developer/answer/10158779`
- Qt 6.8 `QtLoader`：`https://github.com/qt/qtbase/blob/6.8/src/android/jar/src/org/qtproject/qt/android/QtLoader.java`
- Qt 插件部署：`https://doc.qt.io/qt-6/deployment-plugins.html`
- Android 最低可安装 targetSdk：`https://bayton.org/android/android-minimum-targetsdk-matrix`
- Play target API 要求：`https://developer.android.com/google/play/requirements/target-sdk`
- ABI splits：`https://developer.android.com/build/configure-apk-splits`
- 16 KB page size：`https://developer.android.com/guide/practices/page-sizes`
- Android 11 签名要求：`https://developer.android.com/about/versions/11/behavior-changes-11#minimum-signature-scheme`
- Qt 版本支持：`https://doc.qt.io/qt-6/qt-releases.html`
