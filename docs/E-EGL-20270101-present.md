# E-EGL-20270101 · 独立窗口显式提交最小可行性验证

## Recovery anchor

- 用户选择 [E-CAN 第 2 检查点](E-CAN-20270101-canvas.md) 的小型 EGL 对照，仅确认 ARM 转译时测试。基准上游 `e561f17ca216abc0c4f44ac1140f9834f725c26e` / dev1 `e2e9db385c6cbf6c2f3f46c29417bd652fae12fd`；只在 `build/exo-egl-20270101/` 做一次性实验，不更新正式制品。
- [nextlib ffvideo.cpp](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L314-L327) `d274bea48e3e5f62bde778397084e03d4de1891d`；既有实现或不改仍触发转译断开风险，CPU Canvas 不具备无条件取消。此次只区分 EGL 成功交换与不交换即销毁。禁止改变全局预载、MPV、AAC、P0 和质量策略。
- 同签名/同安装数据，只对 5561 提供本地合成片。若不兼容、开销明显过大或崩溃立即停、核实证据。回滚：恢复原 APK `3de8322c3ffdfbf961a242bda203b3dba5e46218651dfbfcc1ea88b097be47be`，撤本轮 reverse 和服务。
- 下一步：确认首个合成色已上屏，另一已渲染颜色在提交前失败、销毁且不上屏，原队列 AVC 成功提交及显示；不等于 4K 逐帧性能或正式应用验收。

## Checkpoint 1：2027-01-01 19:20 CST · 显式提交、拒绝和原队列平台接管均实测通过

- 本机 SDK/NDK r28c 的 [EGL 1.4](https://registry.khronos.org/EGL/specs/eglspec.1.4.pdf) `eglMakeCurrent`、`eglSwapBuffers`、`eglDestroySurface`、`eglDestroyContext` 分开；`verify.py` 对原始 `ffvideo.cpp` 失败，实验分支通过。`probe/observe.apk` `0ea2bb3932db02b6187d0a9dc835f71c7c2d95375b8f8959108a7c45cba8d62f`，同签名、2581 项仅 ARM64 `libmedia3ext.so` 变化；PID 17762 / TID 18315，Android 9，ARM64→x86_64。
- 19:18:51.871 独立 320×240 RGBA 窗口提交蓝色，GPU 和屏幕 RGB 均 (0,0,255)，首次初始化+出帧 89.324 ms。19:18:57.938 GPU 回读 (255,0,0) 后故障注入拒绝交换；解绑、销毁窗口/上下文、配对结束初始化均成功，合计 2.584 ms；屏幕仍然为蓝色、SurfaceFlinger 最后呈现时间两次均为 20812737954164 ns。
- 同一源 `Surface` 平台 AVC：19:19:03.972 configure=0，04.030 非空输出呈现成功，04.040 归还，呈现时间变为 20824887953678 ns，绿色稳定采样 RGB (1,127,5)。同一 PID，未出现原生信号或释放超时。19:19:31 撤销端口和服务并非流式保数据回装，摘要与原包一致，回到桌面。
- `probe/edges.log` `1e36cb8f70b9846b897b18eee6a8da2cdc93e9d52e56936ad7582ae73499f503`，`probe/stats.log` `a46b674a6d4e5c9d85ae3ccc456d432a2f40ed729d3bafe3bae8a3b29b044708`。这是合成色，不是物理硬解、实际视频帧率或长期内存结论。

### 后续真实视频门槛

- 不改与原版 nextlib 仍有 `perform` 风险；直接采用探针会新增 `libEGL.so` / `libGLESv2.so` / `libmediandk.so` 为强依赖，与 `third_party/nextlib-media3ext-compat/rc02/verify.py:90,115–123` 及正常 ARM 不变条件冲突，拒绝入库。
- 可行性通过后，建议仅转译窗口在首帧按需获取公开 EGL/GLES 能力，保留现有预缩放、色彩和旋转转换；复用独立上下文、窗口、RGBA 纹理，校验转换与上传后才交换。只销毁自有资源，避免干扰共享显示与其他解码器；正常 ARM 不加载新依赖。需测真实色彩、掉帧、内存及同 PID 交接。
- 下一步：仅最小验证已完成，不将探针当作候选，按 [原门禁](E-REL-20270101-release.md) 在真实视频、同队列、连续切换和错误路径均达标后才进入上游正式制品；两树合入前须证明依赖、导出、音频增量、双 ABI、四变体和回滚路径完整。
