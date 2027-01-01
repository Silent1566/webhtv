# E-DEVVID-20270101 · 本地集成转译环境切核修复

## Recovery anchor

- 已获准先上游后 dev1，仅本地。第一父基线 `e2e9db385c6cbf6c2f3f46c29417bd652fae12fd`，第二父上游 `5080c58ec540a4394339eefd1b4af187b60efb98`，共同祖先 `d230a635715a48110a95fd952a6bb5c3bc2128ea`。设备归还和 3 组 9 段证据见 [上游实测](E-VID-20270101-video.md)。
- 不合或不改 [原始 nextlib](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/media3ext/src/main/cpp/ffvideo.cpp#L314-L327) `d274bea48e3e5f62bde778397084e03d4de1891d` 不能解决 [已定位的崩溃](E-REL-20270101-release.md)；直接覆盖上游 AAR 又会丢失 [dev1 AV3A](E-DEVRC-20270101-local.md) 增量。选 [上游适配](E-VID-20270101-video.md) 加原有独立音频补丁，转译外走原路径。
- 隔离合并仅允许上述 5 个提交中的文档、主补丁、测试、指纹与锁定制品，保留 MPV、AAC、预载、弹幕及现有 `RELEASE-HOLD`。验收：重放两补丁，核对 ABI、锁、有效 APK 内容及 CPU/画面实测证据，验弹幕及调度测试和四变体。若不通过不得推进 dev1；若合并后需回退，以第一父为主线整体 revert 合并，不混搭产物。下一步：核实冲突和重放结果。

## Checkpoint 1：2027-01-01 20:16 CST · 合并检查点

- 两仓本地对象差集 5 个提交：4 个前置诊断文档提交和 1 个正式修复。隔离工作树 `build/dev1-exo-video-20270101/tree`。主补丁 `aeb80feccaf257cc5b97bfcc3080a69d27d765f4bcb7441dc28e5313e2c09b76`，随后原有音频增量 `bb30951849f3100c29035e78f530aac5831a5acced1742a4ddcf5b1b267a76b5`，重放后源树指纹 `414bc13defada323dd2a14b651505542f9e7fa8a195ecaddda7d6ead9576ff1b`。
- 18 项冲突为 Maven 15 文件、README、prepare.py 和 media-lock。以 dev1 原制品为基准重放双补丁，README 保留两步说明，锁只改 nextlib 主补丁和产物摘要，不以整包覆盖开发版。核实 AAR `ad93bb8120250a4779c6f8fff78dfff471740906702d9b27126be1a9b7292c70` 内仅两个 `libmedia3ext.so` 改变；源包仅 `cpp/ffvideo.cpp` 改变，视频 SHA-256 `5511841dc3859c051a3a9a6c59077e13546ccb6e3608f084f6805d9ba9803c50`，ARM64 JNI 与 5561 最终实测包字节相同。
- 真实 ABI 检查：上游与 dev1 原导出/强依赖集合分别不变，`rc02/verify.py` 通过双 ABI 各 7 个 ELF、16 KiB、API23、27 JNI、50 ASS、37 解码器和 AV3A 编译标志/复用帧统计约束。合并树锁定源码的 9 项宿主渲染测试通过。与第一父相比，应用/MPV/弹幕补丁/音频增量均无差异。

## Checkpoint 2：2027-01-01 20:26 CST · 本地验收

- `gradle-dev.log` 离线成功（9m52s），Mobile ARM64 下 46 项测试通过、无跳过（Exo 调度及诊断 13；弹幕富样式和特效 33）。Mobile、Leanback 各两种 ARM ABI 的 debug 构建全部通过。`scripts/verify_avs3_contract.py --jvm`（3 项）及 `scripts/verify_exo_ass.py` 对四 APK 检查通过，原生库、MPV、许可证和 ASS 与各自锁定候选匹配。
- 相对上一轮本地四个 debug APK，ARM64 包各 61、ARMv7 包各 64 个 `.so` 条目集合相同。除 `libmedia3ext.so` 外，独立重编的 `libcnode.so`、`libexo_dovi_renderer.so` 仅 `.note.gnu.build-id` 不同（替换该 note 后整文件逐字节相同），其他库均完全一致。没有将这两个应用本地库作为代码变更引入。
- 仓库不变量、45 项检查器、5 项稳定制品及 diff 空白检查通过。待提交时 checkpoint 仅提示已授权依赖差异；守卫创建双亲提交和恢复标签后必须从洁净树跑 strict，再仅快进本地 dev1。未推送、未部署新包，非实机硬解或发布放行。
