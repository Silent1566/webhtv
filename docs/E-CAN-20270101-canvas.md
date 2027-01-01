# E-CAN-20270101：仅在确认 ARM→x86 转译时用独立 Bitmap / CPU Canvas

## Recovery anchor

- 用户选 [E-WIN Checkpoint 4](E-WIN-20270101-window.md) 的转译专用适配。源 [nextlib ffvideo.cpp](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L314-L327) `d274bea48e3e5f62bde778397084e03d4de1891d`，不改与原样上游都会保留原窗口断开风险；不能全局跳过、不能提交未初始化画面，不复测 ImageWriter。
- 基准：上游 `a0f2f1690374f67a052d3bf3853df0ff9f0f9e24`，dev1 `e2e9db385c6cbf6c2f3f46c29417bd652fae12fd`。保留 `73b646cf545b31a92bfd90ec697906f319fe5410` Media3 与 `6ce72d7d1b3fc03850fb07df8ac6443e92825e56` FFmpeg，dev1 音频增量和弹幕，MPV 冻结。
- 用户域：仅 5561；只用本地样片、不清数据、不外发、不改默认。回滚核对原包 `3de8322c3ffdfbf961a242bda203b3dba5e46218651dfbfcc1ea88b097be47be` 并撤回环端口。隔离材料在 `build/exo-canvas-20270101/`。
- 按 [原验收](E-REL-20270101-release.md) 先直接比较同片姿态/色彩、实呈帧率、CPU、RSS，确保异常帧在锁定前退出；同队列平台出帧、三组同 PID 双向切换、退出重开、两 ABI 和四变体均为合入条件。拒绝画质、性能或稳定性回退。不能当作物理硬解或发布放行。
- 下一步：以实际渲染路径和隔离测试为准，达标才正式更新，整组补丁/锁/制品和本地回滚标签绑定，先上游再 dev1。

## Checkpoint 1：2027-01-01 19:05 CST · 首轮 CPU Canvas 诊断

- 仅 `ffvideo.cpp`；隔离源码 `ab6123248f4cb0cc2ca05b2d1c8228f848de3529d56a2ce9a5c61b2fc3314f07`，原始 `ac50bd0721ce5f580ddcaa4b23d9cdb7c9441a772cf59bcd0a550644a924172e`。`UsesTranslatedArmWindow` 仅 ARM64→x86_64、ARM→x86，用 Parcel 复制引用、设置几何、按旋转后的 RGBA 尺寸复用 Bitmap，仅转换成功才 `lockCanvas`。上游和 dev1 双 ABI 临时库的完整导出与 DT_NEEDED 各自与原 AAR 相同。
- 样片 `d6fa577e3658fecbffef41aa10ceaaeb7b9b3bc353683f253f96095043a507bf`，5561 原版 PID 14957 稳态短窗三段（未主动触发已知崩溃）；`compare1/observe.apk` `993ddfebee1bc3a6a5dbf4a24e38d90f55dd2cc6ed255eb5ba4a784c36f589e0` 同签、仅一 JNI 变化，带接管探针；PID 16058，API 28 实际 FFmpeg HEVC + EAC3。18:50:31 片尾定位到 11.063 s 后持续呈现。原版/诊断各三个约 6s 窗口，SurfaceFlinger 最近 127 个有效时间戳推算 fps 中位 12.50/12.52，进程 utime+stime ticks/s 71.73/73.54，RSS 末值中位 557/572 MiB；24 fps 源，非满帧结论。35 秒附近活动区域 1920×804，色彩范围相近；非逐帧同刻，未证实画质完全一致。
- 18:51:48.591 归还副本，原 Surface 平台 AVC 18:51:48.611 配置 0、.664 非空输出成功提交；.683 EXO/soft→MPV/soft，51.256 MPV 首帧；同 PID 后续 127 新帧、进度 +6033 ms。`compare1/switch.log` `75c1af8125ffe2374ce9587b62e7c348fdf1d51bfb6abc9eb93dc0443039d96f`。首个回装流式传输停在 52.8%，已核实并放弃未提交的唯一会话；18:56:21 非流式保数据回装 SHA-256 匹配，已撤端口，桌面且无应用进程。
- 真实分支宿主替身：6 个非转译及 5 个转译场景通过（含预转换失败、旋转换轴及绘制失败清黑），独立审查新增 3 个失败场景，`rejected.log` `2410532160e09eb7485444eb848ddb5b8414ce200c0aaf020f855256888bee5b`：实际画布尺寸过大、过小、绘制与清屏都失败。禁止以一次成功或编译成功替代。
- 下一步：验证错尺寸和清屏失败后的归还语义，未达标不在正式目录落库。

## Checkpoint 2：2027-01-01 19:10 CST · 仅保留诊断证据，不合入 CPU Canvas

- `canvas2/source/media3ext/src/main/cpp/ffvideo.cpp` `9079a7a11c8e40db3470774f2cda60e42de229e79979d51f5c1f799164ac8fce` 校验 `getWidth` 与 `getHeight`，不符则不画视频内容、清黑、归还并报告失败。`tests/test_nextlib_window.py` `36788d85031768a6462f64da013cdfde84fe82bc27ac74df5f0d1b04a48675c7` 的 14 个宿主场景剩 **1 个失败**：`drawBitmap`、`drawColor` 同时抛异常后仍提交。`size-fix.log` `d8d9c2e94fc579e49a9968e64b029625921cae6048dedd6fa78652453b79305c`。这是故障注入，不是设备新崩溃。
- 据本机 `android-all-instrumented-9-robolectric-4913185-2-i7.jar` 的 `android.view.Surface` 实现（`platform.log` `fcb46b61b8b5970a279acbf7ebb148b1023c6f8f18b5920863f210f266591654`；参照 [API 28 Surface.java](https://android.googlesource.com/platform/frameworks/base/+/android-9.0.0_r1/core/java/android/view/Surface.java)），`lockCanvas` 持有独立的 `mLockedObject`；`unlockCanvas` 直接抛 UnsupportedOperationException，`release` 仅归还 mNativeObject。软件画布路径 `unlockSwCanvasAndPost` 先提交，再释放并清空锁引用。实际 `BaseCanvas.drawColor(int)` 本身只转调平台，未在设备观察到抛错。不能将清除异常视为确定性填充；若所有写入都失败，直接提交、直接释放、盲重试均不满足原门槛。
- `offline/pack.py` 可从锁定 AAR 重建两个临时包，首轮两树分别核对：仅双 ABI `libmedia3ext.so` 与 sources 中 `cpp/ffvideo.cpp` 变化，dev 增量 `bb30951849f3100c29035e78f530aac5831a5acced1742a4ddcf5b1b267a76b5`。这是失败首版的可重放检查，不得当作可发布制品。未执行无探针三组、真实退出复开、全部形态或正式合入。当前无产品修改和新增安装。

### 若另行批准：仅隔离验证显式提交，不授权变更默认策略

| 选项 | 依据、收益与风险 |
| --- | --- |
| 停止，保留原版 | 不增加渲染成本；上游与开发原版仍有转译窗口原生崩溃风险。 |
| 原版 nextlib 或现 CPU Canvas | 既有 `perform` 风险或上述错误归还问题，均不满足验收。 |
| 只在 ARM 转译独立窗口做显式提交可行性试验 | 本地 SDK `android.opengl.EGL14`、NDK `EGL/egl.h:138–151` 区分 [eglSwapBuffers](https://registry.khronos.org/EGL/sdk/docs/man/html/eglSwapBuffers.xhtml) 与 [eglDestroySurface](https://registry.khronos.org/EGL/sdk/docs/man/html/eglDestroySurface.xhtml)。仅在成功时提交，失败解除当前绑定并销毁自有资源。尚未证明 5561 的兼容性、GPU 开销、帧率、色彩、上下文和原队列可接管；新增图形输出路径不在本轮授权内，未实施。 |

- 下一步：维持阻断，若另获批准先用小型本地合成图验证失败不呈现、原队列可接管、退出资源可回收，任一失败即止；不得改 MPV、AAC、全局图形预载、真实 ARM 或产品默认，仍需原验收和同签名回装。
