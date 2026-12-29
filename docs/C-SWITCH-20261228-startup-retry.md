# C-SWITCH-20261228 · 手动切核起播按有效进度限时恢复

## Recovery anchor
- 目标：手动切换网络点播内核时，若列表已到达则给首个分片加载时间；仍超时自动按原剧集、原核心和进度刷新至多一次。用户在故障分析与方案后明确要求开始。
- 基线：上游 `91db3a0dfc87a8bca9738d8b815ac17fb5f32705`，dev1 `5f70621fe570082e77a08ce48aa8a2fd4991402a`。两端 VideoActivity、PlayerManager、SwitchStartupGuard 及测试。
- 验收：复现慢列表，验证无进展、硬上限、重试上限、会话失效与不适用场景；双端编译、门禁和 5561 定向检查。上游已完成：手机 48/48（7 个新增案例）、电视 ARM64 javac、约束、34 项流程检查、checkpoint 零错误/警告。红灯：缺少策略类及 eligibility；转绿日志 `/tmp/C-SWITCH-20261228-u-green.log`。
- dev1 移植自 `2f797fcc58719c8b55554bf177333328ea98bb7a`，上游恢复标签 `recovery/C-SWITCH-20261228/20261228204743-2f797fcc5871`。保留本地切核请求 ID、代次、所有者及回退关闭设置；dev1 双端编译及 5561 受控 HLS 验收已完成，按本地提交及注释标签恢复。

## dev1 验证与修正
- 慢加载（首版，`slow01`）：MPV 切 Exo，主列表、子列表、首段分别延迟 7.1、6.55、2.6 秒。15 秒时按进展保留 6757 ms，18199 ms 出首帧，未触发手动重试。单次起播硬上限 25 秒；重试不重新武装此宽限。
- 实测红灯（`stall07`）：超时后刷新时进度 377962 ms，选用 Exo 却在普通历史内核选择后用 MPV 输出首帧。手机及电视改为只在本次刷新把所选内核传给取址与准备流程，下一次正常请求仍按原规则选核。扩展测试还发现旧重载不满足内核意图清除契约，现两个显式入口均在提前返回前清除意图。
- 最终包（`stall08`，仅 5561）：首次主列表延迟 19 秒，21:31:12.400 只触发一次自动刷新，保留 967 ms 位置，Exo 硬解重新起播，916 ms 后首帧、1029 ms 后 READY。首帧后曾缓冲，之后媒体会话为播放，进度由 64811 增至 119629 ms。未点击重试。
- 证据：本地与已安装 APK SHA-256 均为 `e56f6a0a1edbcb62379868955fea2c0207d16068ee15ae5addf4c3d2ffa445de`。手机定向测试 76/76（含内核意图、回退和切换原因），电视 ARM64 javac、手机 APK 构建通过；日志 `/tmp/C-SWITCH-20261228-dev-kernel-contract.log`。受控测试使用仓内视频样片，未重放第三方故障地址；电视端未做设备实测。

## 决策与实施顺序
1. 不改：5561 20:10:21.896 至 20:10:36.907 两个 HLS 列表耗时 8622 + 6235 ms，首段启动后仅 31 ms 即报错；再次使用同一 Exo 硬解 4467 ms 首帧。
2. 原样保留上游：`Constant.TIMEOUT_PLAY` 固定 15 秒、`PlayerManager.onPlaybackTimeout` 直接报错；dev1 原 `PlayerManager.java:10663` 手动切换分支还会跳过常规回退。全局加时只会拖慢无响应请求。
3. 采用 WebHTV 适配：仅当前网络点播切核生效；按 Media3 的非空列表和首段事件给有限宽限，无进展不加时；超时后复用刷新取址，不写设置，不重新武装，后续沿用已有策略。
- 接口证据：[Media3 AnalyticsListener](https://developer.android.com/reference/androidx/media3/exoplayer/analytics/AnalyticsListener#onLoadCompleted(androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,androidx.media3.exoplayer.source.LoadEventInfo,androidx.media3.exoplayer.source.MediaLoadData))；本地 `ExoPlayerEngine.getPlayer`、`PlayerManager.switchPlayer`、`VideoActivity.onRefresh`。不变更二进制、依赖或外部 API。
- 每仓独立本地提交、注释标签；回滚用对应提交的 git revert，先 dev1 后上游。
