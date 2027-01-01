# Ministro 与 Android 16 KB page size

> 状态：调研完成，构建待迁移
> 适用范围：Qt for Android Provider 与使用 Provider 的 Qt 应用
> 参考：<https://developer.android.com/guide/practices/page-sizes>

---

## 结论

Android 15 开始支持 16 KB memory page size。启用 16 KB 页的设备要求进程加载的所有 native `.so` 都满足 16 KB ELF 对齐，而不只是 Provider 里的 Qt `.so`。

因此：

- **只更新 Provider，不能保证现有 Qt 应用继续运行**；
- Provider 的 Qt / QSkinny / 附加 `.so` 必须 16 KB 对齐；
- 每个 App 自己的主 `.so` 也必须 16 KB 对齐；
- App 的 Java 代码、QML、资源本身不需要为 16 KB 修改；
- APK 打包需要使用 16 KB 对齐流程；
- 如果某个 App 自身主库已经 16 KB 对齐，那么后续更新 Provider 的 Qt 运行库时，该 App 可以不必重新打包。

---

## ELF 对齐要求

每个 `.so` 的 `PT_LOAD` 段 `p_align` 必须满足 16 KB 要求：

```text
p_align >= 0x4000
```

检查方法：

```bash
readelf -lW libfoo.so | grep LOAD
```

当前项目实测：

| 文件 | 当前 `p_align` | 结果 |
|---|---:|---|
| `libQt6Core_arm64-v8a.so` | `0x1000` (4 KB) | FAIL |
| `libQt6Gui_arm64-v8a.so` | `0x1000` (4 KB) | FAIL |
| `libQt6Quick_arm64-v8a.so` | `0x1000` (4 KB) | FAIL |
| `libQt6Widgets_arm64-v8a.so` | `0x1000` (4 KB) | FAIL |
| `libplugins_platforms_qtforandroid_arm64-v8a.so` | `0x1000` (4 KB) | FAIL |
| `libqskinny_arm64-v8a.so` | `0x1000` (4 KB) | FAIL |
| `libqskqmlexport_arm64-v8a.so` | `0x1000` (4 KB) | FAIL |
| Example1 `libexample.so` | `0x1000` (4 KB) | FAIL |
| Example2 `libexample2_arm64-v8a.so` | `0x1000` (4 KB) | FAIL |

因此当前的 Qt 6.7.3 预编译库、QSkinny 库和两个示例的主库都不满足 16 KB 对齐。

---

## 为什么只更新 Provider 不够

Android 加载一个进程的原生库时，会分别加载：

- Provider `nativeLibraryDir` 中的 Qt / QML / 插件库；
- App `nativeLibraryDir` 中的 App 自己的主库。

如果只把 Provider 里的 Qt 库替换成 16 KB 对齐版本，而 App 自己的 `libexample.so` 或 `libexample2_arm64-v8a.so` 仍是 4 KB 对齐，那么在 16 KB 页设备上仍可能加载失败。

需要区分：

- **未对齐的 Qt 库**：更新 Provider 可以修复；
- **未对齐的 App 主库**：必须重新构建并更新该 App 的 APK。

---

## 构建迁移要求

### 1. Native 库编译/链接

使用支持 16 KB page size 的 NDK（r28+ 优先），或在链接参数中加入：

```text
-Wl,-z,max-page-size=16384
```

当前 Provider 中的 Qt 6.7.3 预编译库需要重新构建，或替换为 16 KB 对齐的 Qt 构建产物；只改文件属性或软链接不能改变 ELF `p_align`。

需要重新构建的范围：

- Qt 官方库；
- Qt Android 平台插件；
- Qt QML 插件；
- QSkinny / QSkinny 依赖库；
- Example1 / Example2 自身主库；
- 未来所有进入 Provider 或 App 的 native `.so`。

### 2. APK 对齐

当使用未压缩 native 库或需要满足 Android 15+ 打包要求时，应使用支持 16 KB 的 `zipalign`：

```bash
zipalign -P 16 -f 4 input.apk output.apk
```

当前环境 `build-tools/34.0.0/zipalign` 不支持 `-P`，需要升级 build-tools 或使用支持 16 KB 对齐的 AGP/Gradle 版本。

当前示例和 Provider 的 manifest 都设置了：

```xml
android:extractNativeLibs="true"
```

即便如此，ELF 本身的 `p_align` 仍必须满足 16 KB 要求。

### 3. 建议的构建防线

构建脚本应在打包前对所有 `.so` 检查：

```text
PT_LOAD p_align >= 0x4000
```

不满足时直接失败，避免 4 KB 库再次混入 Provider 或 App APK。

---

## 运行时检测

SDK 提供：

- `SDK/org/kde/ministro/QtElfInspector.java`
- `SDK/org/kde/ministro/QtRuntimeCheck.java`

### ELF 检测内容

`QtElfInspector` 直接读取 `.so`，解析：

- ELF32 / ELF64；
- `e_machine` → ABI：
  - `AArch64` → `arm64-v8a`
  - `ARM` → `armeabi-v7a`
  - `X86-64` → `x86_64`
  - `I386` → `x86`
- 所有 `PT_LOAD` 段的 `p_align`：
  - 记录最小值/最大值；
  - 判断是否满足 16 KB 对齐；
- `.note.android.ident`：
  - 前 4 字节小端整数是编译目标 Android API level；
  - 例如 Qt 6.7.3 的库当前记录为 API 23；
  - 若库没有该 note，显示 unknown。

### 设备环境检测

`QtRuntimeCheck` 同时读取：

- Android 版本名：`Build.VERSION.RELEASE`
- Android API level：`Build.VERSION.SDK_INT`
- 设备实际内存页大小：

```java
Os.sysconf(OsConstants._SC_PAGESIZE)
```

显示内容包含：

```text
Runtime check
  Android version: 12
  API level: 31
  Device page size: 4096 bytes (4 KB)
  Required 16K alignment: 16384 bytes (0x4000)
  Loaded libs: 12, 16K bad: 12, API bad: 0, ABI bad: 0
  libQt6Core_arm64-v8a.so: ABI=arm64-v8a OK, API=23 OK, align=0x1000, 16K=FAIL
  ...
```

判定规则：

- 16 KB 兼容：所有 `PT_LOAD` 的 `p_align >= 0x4000` 且是 16 KB 的整数倍；
- API 兼容：`deviceApi >= libraryMinApi`；
- ABI 兼容：库 ABI 在当前设备 `Build.SUPPORTED_ABIS` 中；
- 当前设备页大小是 4 KB 时，4 KB 对齐库可能仍能运行，但会明确显示 `16K=FAIL`；
- 当前设备页大小是 16 KB 时，`16K=FAIL` 库会直接不兼容。

### 显示位置

- Example1：Java 状态页 `Timing` 后显示 `Runtime check`；
- Example2：QML 页面 `Load timing` 后显示 `Runtime check`。

---

## 参考链接

- Android 16 KB page size 指南：
  <https://developer.android.com/guide/practices/page-sizes>
- NDK C++ 库支持：
  <https://developer.android.com/ndk/guides/cpp-support>
- Android ELF / linker namespace：
  <https://source.android.com/docs/core/architecture/vndk/linker-namespace>
