# E-WIN-20270101 · 仅 ARM 转译环境隔离 nextlib CPU 输出窗口

## Recovery anchor

- 用户选择 [E-REL 方案 1](E-REL-20270101-release.md)：仅确认转译时采用独立窗口；普通 ARM 维持原行为。上游 `f0dbb604ed3ee08d74036503d45e9ff76dace385`，dev1 `e2e9db385c6cbf6c2f3f46c29417bd652fae12fd`。仅本地开发验证，发布冻结。
- [nextlib 0.21.0](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L314-L327) `d274bea48e3e5f62bde778397084e03d4de1891d` 的调用不作全局删除。FFmpeg `6ce72d7d1b3fc03850fb07df8ac6443e92825e56`、Media3 `73b646cf545b31a92bfd90ec697906f319fe5410` 和其余解码器不改。
- 用户域仅 5561，原包回装 SHA-256 `3de8322c3ffdfbf961a242bda203b3dba5e46218651dfbfcc1ea88b097be47be`，不清数据。隔离目录 `build/exo-window-20270101`。不提交中间包、标记和个人媒体数据。

## Checkpoint 1：2027-01-01 18:14 CST · 先核对独立引用及软转平台接管

- 事故和两个诊断包证实退出窗口时 `perform` 未返回。验收沿用 E-REL 第二检查点，失败不合入；仅模拟器平台解码成功不代表实际硬件或物理 ARM 通过。
- 下一步：先验证映射、独立引用、失败帧及释放后接管；再决定是否进入正式补丁、制品与双分支验收。

## Checkpoint 2：2027-01-01 18:28 CST · 首个独立窗口实验（诊断，不合入）

- 先失败：未改 `ffvideo.cpp` 缺少转译判定/引用隔离；候选按 ARM 编译目标读取 `ro.dalvik.vm.isa.arm64=x86_64` 或 `ro.dalvik.vm.isa.arm=x86`，通过公开 Parcel 对同队列建立第二个 Surface wrapper。原视图仅借用。`first/observe.apk` `9870ea6a3c34d9e1051dc7d41e05c58d367fd8211da14ca2792ca5cf3f805bfe` 仅替换单库；PID 10924/TID 11471，18:21:46.995–.998 归还独立 NDK 引用并返回；MPV 同 PID 49.319→61.262s，出现首帧、音频写入。`first/probe.log` `2747c22bb68ed55f538725133687aa4b147ecea485ad04fdb5ae89d65265ada4`。
- `PlayerManager:3249–3260`、`PlaybackActivity:1143–1153` 的正常操作会重建，不能证明原队列可用。仅诊断 `same/observe.apk` `d1765b60f16689cfca6104025b6a658c9e03b91ddb6f93bbc92a698c0a37cd84` 在同一次释放中对原 jobject 建立平台 AVC 解码并提交本地合成 320×240 帧。PID 12124/TID 12671，18:27:25.957 configure=0、26.025 非空 output 提交成功、26.036 归还，26.047 EXO/soft→MPV/soft，27.563 MPV 首帧。非物理硬解证明。`same/probe.log` `1c689c27482921eac3a025a4b59cfea3c86cde5df4c14ab769af8af918822030`。两次均已回装核验，18:28:01 清理端口。
- **否决初版**：预转换可避开转换失败后持锁，但异常缓冲布局的保护测试未通过，公开 NDK 只有 unlockAndPost，不能直接交付。下一步在隔离副本验证 [ImageWriter](https://developer.android.com/reference/android/media/ImageWriter#dequeueInputImage()) 可取消帧，失败则保持阻断；诊断代码不能进入提交。

## Checkpoint 3：2027-01-01 18:32 CST · 否决 ImageWriter 诊断，不复测该包

- `writer/observe.apk` `d92f48c190b92d0a3aaa048d3024c19a671dfcedccea02c50aa0e3d56f4efc71` 与原版相比新增单个辅助 DEX 并替换单库。18:30:45.565 格式 34、.573 取消成功；18:30:46.424 PID 13319/TID 13864 SIGABRT，系统自动重启 PID 13895 后 18:30:55.908 同型。停止操作、封存、18:31:32 核实回装原包和撤销端口，18:31:56 桌面且无应用进程。
- 两次均为系统 `android.media.ImageWriter$WriterSurfaceImage.getPlanes` → `NewDirectByteBuffer` 有挂起异常 `UnsupportedOperationException: Pixel format: 0x4 is unsupported`。这是 API 28 实验特有的不同故障，不可当作原始 Houdini SIGSEGV 回归。`writer/abort.log` `2e4bf268b45ac269228ce55ef2db340cb7d57f19de99a8d4d5d439100bb590a3`；当前无正式补丁/制品修改。
- 下一步：不可继续运行 ImageWriter 包，仅复核可安全取消的替代方案。

## Checkpoint 4：2027-01-01 18:34 CST · 帧写入取舍（未获准，不动正式实现）

| 选择 | 影响和限制 |
| --- | --- |
| 不改 | 保留原有构建与默认值，原 SIGSEGV 未修；不接受误判为已合入。 |
| 仍用原生锁 | [NDK 窗口契约](https://developer.android.com/ndk/reference/group/a-native-window#anativewindow_unlockandpost) 没有取消接口。[nextlib 原版](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L250-L258) 为异常丢帧依赖非公开断开。独立窗口的接管虽已实证，但禁止重走私有指针或提交未初始化内容。 |
| 转译环境独立 CPU Canvas + Bitmap（建议仅先试验） | 仅对已确认 ARM→x86 的场景，在独立 Surface 上将 RGBA 像素预写入可复用软件 Bitmap，再用 [Surface.lockCanvas](https://developer.android.com/reference/android/view/Surface#lockCanvas(android.graphics.Rect))、[Canvas.drawBitmap](https://developer.android.com/reference/android/graphics/Canvas#drawBitmap(android.graphics.Bitmap,float,float,android.graphics.Paint)) 与 [unlockCanvasAndPost](https://developer.android.com/reference/android/view/Surface#unlockCanvasAndPost(android.graphics.Canvas)) 成对提交，转换失败必须在锁前终止。锁后异常必须先确定性填充再结对归还，不能假设 Canvas 有取消接口。 [AndroidBitmap_lockPixels](https://developer.android.com/ndk/reference/group/bitmap#androidbitmap_lockpixels) 须核实际可用性。额外一张 3840×1608 RGBA 为 23.55 MiB，24 fps 一次满帧复制约 565 MiB/s（非实测）。可能改变掉帧率、色彩或旋转；不同于仅替换退出调用，未获准前不动。 |

- 门禁：独立实验仍限原 5561、恢复原安装包；除 E-REL 所有门槛外，验旧/新帧率、CPU 与常驻内存、色彩旋转、锁前失败和同 Surface 接管。禁止碰 MPV、AAC、预载、全局渲染策略、质量默认值，禁止复测 ImageWriter 包；不达标不合入。
- 回滚：尚无产品变动；若通过，补丁、源码、双 ABI 和锁同提交及标签整组恢复。下一步：决定是否允许转译环境改变帧写入方式。
