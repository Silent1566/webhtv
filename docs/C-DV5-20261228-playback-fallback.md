# C-DV5-20261228 — Profile 5 播放回退

## Recovery anchor
- 目标：用已有反馈纠正错色和持续失步，先修 Silent1566，再按差异同步 dev1。用户已明确要求实施，不依赖反馈方重测。
- 上游基线 bf29551923daf6b68bd189888236e9f57ebd431b，dev1 基线 c75ee52b74621d8e94b2d4610522d61f6c69dff1。仅 App 播放层、测试、既有错误提示资源与本文；不改 native、锁或设备安全门槛。
- 验收：dvhe.05.08 和 dvh1.05 均不允许假 HDR10；保留原生、独立映射和兼容 DV7；避免进入音频独播、持续漂移或重试循环。单测不是实机色准和吞吐验收。
- 现状：已将 Silent1566 的 `67414989c0da9c0bc0bc833458f381152aed08cc` 定向移植到 dev1，保留本分支的内核切换、轨道选择和解码回退策略。

## dev1 同步与验证
- 首次移植时，重复的调度语句使检查落在了启动路径。已移至 `PlayerManager.publishPlaybackTelemetryTick()`，确认全文件仅这一处调用；直接比对两端的周期回调、MPV 检查、Exo 回退及错误提示方法体，并核对换片、重建时的状态重置。
- 校正后重新验证：Mobile arm64 13 组 101 项全部通过，无跳过；Leanback arm64 Java 编译、仓库不变量、45 项验证脚本测试、diff 与 task guard 检查均通过。
- 剩余验证仅限硬件表现：有同型设备及相应样片时再核对实际颜色和持续播放能力，不需要反馈方重测。

## 实施与验证
- ExoUtil 仅保留兼容 P7 的 HDR10 回退；Dv5PlaybackPolicy 按选中轨和可播放的备选轨判断。对没有可用视频路径的非加密 P5，异步复查播放器、片源、准备序号和实时轨道，避免空播、重复软解和重复提示。
- PlayerManager 在正常速度点播时检查选中轨、实际解码和 VO。自动输出且允许解码回退时，已落到软解的 P5 + gpu 沿用单片一次的恢复逻辑，保留位置，转用 gpu-next 的映射；下一片恢复原模式。Vulkan 仍需自动渲染、原生 DV 不支持、打包和设备能力达标，未放宽直通限制。
- MpvDv5PlaybackPolicy 用连续两段 3.5–7.5 秒的有效播放窗口判定：每段输出丢帧增加至少 50、绝对偏差至少 1.5 秒且同向扩大至少 0.5 秒。持续失步时暂停并提示可用替代方案。中断、换片、跳变或无效样本不延续窗口。
- 原 Exo 测试在 dvhe.05.08 反例上失败，修正后通过。Mobile arm64 定向 12 组 87 项通过（含反馈序列、暂停/拖动中断、其他轨道和硬解反例），Leanback arm64 Java 编译通过。仓库不变量、34 项验证脚本测试、diff 与 task guard 检查通过。
- 限制：反馈设备 NOP-AN00 未实测；日志数值回放不等于实际像素或 4K60 吞吐验收。未强制开 Vulkan、零拷贝、跨内核切换或持久化软解；不涉及 native、打包和锁文件。

## 方案与依据（2026-12-28）
- 不改：反馈包 a0961ca0b291faa2a3406273d2c19dec8a8749d8，3840×1608 60 fps P5。Exo 首帧为降级 HDR10，MPV 输出 gpu、软解 hevc，43.425 秒丢 1251 帧、无重缓冲，关 LUT 后偏移仍从 4322 增至 11757 ms。
- 原样同步：上述 Silent1566 基线 `player/exo/ExoUtil.java:1388–1470` 把不兼容的 P5 重标 HEVC/PQ，未转换像素。`player/engine/MpvPlayerEngine.java:1208–1299` 根据请求而非实际解码选择 gpu/gpu-next；`player/PlayerManager.java:7673–7707` 原恢复只覆盖无帧和初始化失败，无法处理已有帧但持续失步。
- 采用：只允许真实原生或映射路径，不把换标签当变色；沿用现有受限恢复机制。`player/exo/ExoDv5GpuRenderer.java:61–76` 注册独立硬件映射；`androidx/media3/mpvplayer/MpvPlayer.java:1717,5708–5726` 区分运行时 VO 与配置，保留视频禁用、队列和软件回退限制。引用为该基线的本地源码，路径相对于 app/src/main/java 或 com/fongmi/android/tv。
- 回滚：分别 revert 两仓对应原子提交，可由 task_guard 本地恢复标签定位；不改持久化设置。
