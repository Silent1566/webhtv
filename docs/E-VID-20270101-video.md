# E-VID-20270101 · 转译专用真实帧显式提交

## Recovery anchor

- 用户批准 [E-EGL 的逐帧方案](E-EGL-20270101-present.md)，上游基准 `3e96168b37ea0935e211a42c3371f576cb77368f`、dev1 `e2e9db385c6cbf6c2f3f46c29417bd652fae12fd`；范围仅 nextlib 主补丁、重放输入校验、匹配 AAR、源码、锁与回归。仅在 `build/exo-video-20270101/` 先实验；不混 MPV、AAC、全局预载、P0、默认画质。
- 不改和原版 [nextlib](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L314-L327) `d274bea48e3e5f62bde778397084e03d4de1891d` 保留危险断开，Canvas 双异常未通过，EGL 固定测试色通过但不可把探针入库。选仅确认 ARM 转译时借用源 Surface、独立副本、按需获取 EGL/GLES、沿用原转换和旋转，完整绘制后显式交换。
- 5561 仅本地 4K HEVC + EAC3 片。比较原版实呈、CPU、内存、色彩和旋转；若明显过重或失败停止回装，不通过不合入。强依赖、JNI、普通 ARM、音频增量均不变；同队列输出、异常回收、连续三组双向、退出复开及两 ABI 四变体按 [E-REL](E-REL-20270101-release.md) 验收。
- 回滚：撤回环服务，同签名保数据覆盖原 APK `3de8322c3ffdfbf961a242bda203b3dba5e46218651dfbfcc1ea88b097be47be`；正式制品只按整组恢复标签回退。下一步：在独立目录先核验单库与设备负载，再决定是否具备进入上游正式重放的前提。

## Checkpoint 1：2027-01-01 19:32 CST · 无探针首切与同片数据

- `lab/` 与 `dev/` 视频源同为 `06074e8c5fa955987046ce780c78460989362b056fd66c7c4c18aedc5065ab60`，`tests/gate.py` 在原版红、候选绿。ARM64 开发版仅替换一个 JNI，导出、强依赖与原版一致，LOAD 对齐 0x4000，`dev/observe.apk` `85e46347068e50c491f8dcc7888af010a4988edec6243e8275643bfaf9c4050b`。
- 5561 PID 18768，本地样片 `d6fa577e3658fecbffef41aa10ceaaeb7b9b3bc353683f253f96095043a507bf`。19:27:09 软解 FFmpeg HEVC / EAC3，11.395 首帧。三段约 6s，较 [E-CAN 原版](E-CAN-20270101-canvas.md) 实呈中位 12.50→12.48 fps，平均 12.49→12.32；CPU ticks/s 平均 73.07→75.57，中位 71.73→66.38（候选 97.26/66.38/63.07）；RSS 末值中位 557→517 MiB，新帧中位 74→74。该设备原版已非满帧，不能推断真机功耗。画面方向正常、色块分布相近，尚非同刻逐像素对照。
- 19:28:12.473 EXO/soft→MPV/soft，13.921 首帧，同 PID 实呈 24.08 fps、127 新帧、进度 +6098ms。`dev/session1.log` `97a791103dc727269f298d58a46af6d23b90a95da548153466b238b710c32732`，`dev/edges.log` 无记录。19:29:04 已撤端口、原 APK 摘要一致。首轮不抵正式三组，下一步：独立复核、旋转和同队列交接、错误注入、最终候选三组。

## Checkpoint 2：2027-01-01 19:51 CST · 错误释放与原队列验证

- 首版 `Close()` 会在平台销毁失败时提前丢弃句柄和卸载库。`tests/cleanup.py` 原本在首次解绑失败后即红；`fixed/` 只移除已确认归还的句柄，销毁未完成则记录错误并保留 EGL 依赖；终止时仍失败则延至下一次转译生产者初始化前再清理，绝不保留 Java Surface 或帧像素。`tests/defer.py` 对解绑、窗口、上下文、显示与持续失败→恢复全部通过。修正视频源 `5511841dc3859c051a3a9a6c59077e13546ccb6e3608f084f6805d9ba9803c50`。
- 本地 `web/r90.mp4` `d767cdf6c9a76b1f32dab434fa09d28f6eb46ae568c50fa3e3555b145dd71afb` 仅重封装显示矩阵，音视频流摘要分别相同。诊断包 `5f1b2b5f04470ea775b40ac625d8bedb62f7cc83b628af567d1e7c1be733ba11`，PID 20831，19:48:14.431 TID 21648 交换 1608×3840 / 270° 顺时针，与 +90° 逆时针显示矩阵一致。1080×1920 竖屏同 PID 新增 45 帧、7.38 fps、音频服务计数推进 280448、进度 +3164ms，画面与源对照方向一致；不能将横屏帧率外推至旋转场景。
- 退出时 TID 21648 19:49:49.268 在原 Surface 上平台 AVC configure=0，.346 非空输出成功提交，.383 归还，HomeActivity。TID 20904 的 eglSurfaceAttrib EGL_BAD_MATCH 是界面 RenderThread 请求交换行为的警告，不是视频交换错误。19:50:18 回装成功，`handoff/proof.log` SHA-256 `e77b570eea8ef6a27c4603742b10e9d230bd42a7f55916a5d9e45fa9096aa359`。下一步：去除接管探针，3 组各自同 PID 切换并退出重开。

## Checkpoint 3：2027-01-01 20:10 CST · 无探针三组验收

`fixed/observe.apk` SHA-256 `c475ee49529ca38430373e2c74fba07654710e499de66cc91a31f0c9c87e1105`，同签名，包内仅 ARM64 的 `libmedia3ext.so` 变动，库 SHA-256 `d77abe1363ee8a82a8a4734b28c3e18cf092f4ab8151663491be46b7f0b2fd8a`。5561 的 PID 22379，独立 VIEW 打开同内容不同路径，正常 BACK 到 Home 再重开；三次都经历 MPV → EXO/hard → EXO/soft (FFmpeg HEVC + EAC3) → MPV/soft (HEVC + EAC3)。每格为呈现时间戳新增数 / 进度增量 ms / 同一活动音轨 AudioFlinger Server 增量。时间戳环最多保留 127 项，播放进度按媒体会话离散更新，非瞬时速率。

| 开始 CST | MPV | Exo 软解 | MPV 回切 | 回切 RSS MiB |
| --- | --- | --- | --- | ---: |
| 19:52:50 | 127 / 5970 / 308224 | 77 / 5483 / 292864 | 127 / 9067 / 291840 | 590 |
| 19:55:15 | 127 / 6069 / 303104 | 74 / 8662 / 284672 | 127 / 6048 / 285696 | 586 |
| 19:57:12 | 127 / 6085 / 300032 | 76 / 8143 / 292864 | 127 / 6000 / 295936 | 562 |

- 实呈 12.50–12.52 和回切 24.08 fps，九段非黑、音频和进度均持续；退出后 RSS 347 MiB 左右。无 SIGSEGV、ANR、release 超时或 EGL 清理失败。初次 MPV/hard 打开时有原有 codec failure 标记，其后解码与首帧成功；回切后未见新的同类错误。退出时 EGL_BAD_MATCH 对应 TID 22452 RenderThread 的 EGL_SWAP_BEHAVIOR，并非视频线程。19:59:44 验证原 APK 全摘要一致，服务和唯一反向端口已撤。
- `build/exo-video-20270101/fixed/v{2,3,4}/accept.log` SHA-256 依序 `e3c40b56d191354d4e0e02b630bb2641c3cbfd4091f8d8819f5fb55da8db6c45`、`8765441ecc9859dc95746a68064af96d92b3db191048ad513fdf65f7c44b53ea`、`fd1ca934dd057052d4dce2099f75004c70b2386ccf1b420e819297c8675a441a`。每组有三个时段的截图与数值日志。
- 正式补丁 `aeb80feccaf257cc5b97bfcc3080a69d27d765f4bcb7441dc28e5313e2c09b76` 仅替换 `ffvideo.cpp` 块，空白上下文以空行保存。隔离 Git 根中从原始树 `git apply --no-index --whitespace=error` 重放，叠加 dev1 增量后分别核对音视频源码。两种 ABI 上原锁与新库的强依赖及全导出集合相同。AAR 仅两份视频 JNI 不同，sources.jar 仅视频 cpp，POM 未变，module 和校验旁车重算。`rc02/verify.py` 各 ABI 7 ELF、16 KiB 对齐、API 23、27 JNI、50 ASS、37 decoder 通过。
- `scripts/tests/test_nextlib_window.py` 从锁定 sources.jar 提取真实渲染分支，在宿主替身中编译运行，覆盖非转译、旋转、释放顺序、失败不提交等 9 项；原版转译分支红，最终源与生成的源包均为 9/9 通过。

## 上游结论与回退

- 上游锁定 AAR `ae8d003fa2285395e5155356d6a3e71589de40636fdb5633c97855ee45547d17`。`--offline` 初次因插件仓库缓存未命中停止；仅在本次构建 init 脚本启用已有文件缓存，保持项目依赖源与默认值不变。`gradle-up-local.log` 5m50s 成功，Exo 调度 / 诊断 13 项均通过。Mobile 与 Leanback 各 arm64-v8a / armeabi-v7a 共四个 debug APK 的 `verify_avs3_contract.py --jvm --apk …` 通过（JVM 3 项），验证原生库、许可证和 MPV 字节；各包摘要见 `up-apk.sha256`。仓库不变量、34 项检查器、5 项稳定制品、`git diff --check` 通过。提交前 checkpoint 唯一提示为上述获准依赖差异，干净树须再跑 strict。
- 结论：已满足本地目标。仅明确映射的 ARM 转译进程改用独立同队列窗口和动态加载的 EGL/GLES，普通 ARM 原 CPU 路径不变。没有验证实体 ARM、物理硬解或电视实机，不提升发布状态。驱动若持续拒绝清理则保留相关句柄并阻止新生产者；不以坏帧换成功。
- 恢复：若出现回归，整组撤销本次提交（含锁、补丁、旁车与源码）回到 `3e96168b37ea0935e211a42c3371f576cb77368f`，不能混搭 AAR；保留原设备包及开发分支增量。下一步：在 dev1 新隔离树合入通过的上游提交，验收后才快进。
