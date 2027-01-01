# E-REL-20270101 · Exo 软解退出时的原生崩溃（本地评估）

## Recovery anchor

- 只诊断用户手动切换 Exo → MPV 时旧播放器的退出。上游 `d230a635715a48110a95fd952a6bb5c3bc2128ea`，dev1 `e2e9db385c6cbf6c2f3f46c29417bd652fae12fd`。沿用 [RC02 来源](E-FULL-20261230-stable-media.md)，不合并无关候选，不推送、不分发。
- 上机限 5561（x86_64 / ARM64 转译，Mobile debug），切换异常先取证，撤销专用回环转发，同签名覆盖回装 `3de8322c3ffdfbf961a242bda203b3dba5e46218651dfbfcc1ea88b097be47be` 并验证安装路径摘要。诊断包不是修复候选。
- 仅在 dev1 工作区忽略目录 `build/exo-rel-20270101/` 留存本地脱敏证据及构建副本。不保存原片链接。上游评估不改正式补丁、库、默认策略和发布状态。

## Checkpoint 1：2027-01-01 17:27 CST · 旧视频解码器 JNI 未返回

- 用户现场 TID 6219、原包本地对照 TID 7465、单 DEX 诊断包 TID 8696：同为 ExoPlayer:Playb，SIGSEGV `0xdead0000`，libhoudini.so 偏移 `2f1ab7/32c09e/2f6090`。与之前故障地址不同的联合实验分开判断。
- 合成 HEVC Main L150 3840×1608/24 + EAC3 48 kHz 双声道，SHA-256 `d6fa577e3658fecbffef41aa10ceaaeb7b9b3bc353683f253f96095043a507bf`。原包首次本地 Exo/soft → MPV/soft，17:10:24.828 开始释放、.929 信号、25.349 超时、.437 切核记录，PID 6366 死亡。`baseline-red.log` SHA-256 `793335833f364c0052a4a8637016e4906ced517cab5e97d9bda258f3af0d4a72`。
- 在原 APK 2581 个条目中仅换 `classes31.dex`，61 个 .so 不变。诊断版 `9a57619522113e04d767d773cda7c81407d15495ef643dfc01443493674cd3fc`，同片在片尾后定位到片中恢复，再切换。17:24:18.383 解码线程等待返回、4 次帧归还检查均返回，进入 `FfmpegVideoDecoder.ffmpegRelease`；.442 同线程崩溃，未见返回或音频释放；.850 超时。`trace1/diagnostic-red.log` SHA-256 `0303fe0f8d6803d5ca71ae8a193a1f6c94c042ffc55b2c4b3f6c6d8103a8f4bc`。17:24:57 已回装原包并撤销端口。
- [nextlib 标记版本 ffvideo.cpp:32–67](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L32-L67) 为让下一解码器接管，直接调用 `perform()`；[同文件:314–327](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L314-L327) 先断开再释放窗口。WebHTV 重放 `ffvideo.cpp:463–470` 先调用这一段再析构上下文。不能据转译栈直接归因。
- 下一步：分辨断开函数指针、NDK 引用释放和 FFmpeg 上下文析构。保留原始时序及资源回收语义；候选必须在同样片消除信号、超时、黑屏，确认实际音视频进度、连续切换、关闭和复开。

## Checkpoint 2：2027-01-01 17:34 CST · CPU 输出断开位置及候选边界

- 目标运行环境：Android 9 API 28，系统主 ABI `x86_64`、Native Bridge 属性 `libnb.so`，ARM64 包运行崩溃帧在 `libhoudini.so`。同版 JNI 本地 NDK r28c / CMake 3.22.1 / API 23 / c++_static / Release 重建与原包 `libmedia3ext.so` 等长，恰好 20 字节仅在 `.note.gnu.build-id` 不同。不是整库字节一致。
- 第二个诊断包 `4ef60ca6a3cd3e3d4221adee3890e327d87a0880d3e63c1e596694328ec3557a` 仅 `lib/arm64-v8a/libmedia3ext.so` 不同，原 DEX、其余 60 个 .so、证书不变，16 KiB 对齐通过。原调用前后仅加成对日志。同片、同软解，PID 9559/TID 10174：17:30:57.013 `surface-before`、.014 `perform-before`、.074 相同段错误，未见 `perform-after`、`ANativeWindow_release` 前标记或上下文析构。随后 .491 超时、.584 切核记录、.988 原进程死亡。`trace2/diagnostic-red.log` SHA-256 `4650a312be574e90d4531dff8dbac78e08e33fdab4cf9f86bb0d43da93edadf3`。17:31:36 原包已核验，专用端口已撤。
- 定位限 [ffvideo.cpp:65–66](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L65-L66) 取指针并调用 `perform(window, 14, 2)` 这一段；不能证明具体 ARM 指令、模拟器内部缺陷或物理 ARM 复现。改超时时间、音频或 MPV 均不在这段路径内。

| 选项 | 证据与取舍 |
| --- | --- |
| 保持现状 / 不改 | 不改变兼容行为，但本地原版已复现，继续阻断放行。 |
| 原样 nextlib | 上述上游同样直接调用 `perform`；[上游的意图](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L32-L41) 是解除 CPU 连接，使 MediaCodec 可以接管，不能全局空操作。 |
| 仅在明确 ARM 转译环境用独立生产者引用（建议隔离验证） | [Android Surface](https://developer.android.com/reference/android/view/Surface)、[Android 9 Surface.java](https://android.googlesource.com/platform/frameworks/base/+/android-9.0.0_r1/core/java/android/view/Surface.java)、[NDK 原生窗口](https://developer.android.com/ndk/reference/group/a-native-window)。试验以公开 Parcelable API 取得同一队列的独立 Surface 引用，成对释放该引用与 NDK 引用，保留借入的原 Surface；须实测下一个输出能接管，不能假设仅 release 旧窗口就自动断开。非转译保留原行为。 |
| 仅跳过断开（只作对照，不交付） | 可能残留 CPU 连接或错误提交无效画面。`DiscardLockedBuffer` 也调用该指针，不能只改正常退出。 |

- 约束：不触碰 MPV、预载、音频、默认解码或质量档。异常帧不得上传未初始化内容；正常/异常路径均不得泄漏窗口、重复释放或释放调用方 Surface。先隔离、单变量、回装；无有效软硬交接证据不合入。
- 候选通过标准：本地同片 3 组独立同 PID 双向切换，各播放段有实际内核、音频输出、新呈现 >12 帧及进度 ≥2100ms，且无原生错误/释放超时/黑屏/卡死。另核对 Exo 软转平台解码、退出重开、错误路径、原生 ARM 分支不变、两 ABI 与四变体制品、锁/许可证、可重放输入；只作本地开发评估，缺真机、TV 或物理硬解不算发布放行。
- 回滚：实验包原位回装上述原 APK、撤当前转发；正式修复若达标，以独立恢复标签为界按 dev1 / 上游逆序整组回滚，不混装单库。下一步：决定是否开展明确转译环境的独立窗口实验。
