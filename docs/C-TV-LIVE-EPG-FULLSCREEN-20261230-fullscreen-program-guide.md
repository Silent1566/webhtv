# C-TV-LIVE-EPG-FULLSCREEN-20261230 · 修复移动端全屏直播节目单入口

## Recovery anchor

- 用户指定在 Silent1566 先改、用 emulator-5556 验收后提交推送，再合并到 dev3 复测。起点 `01868851b506e95181ddb388734a79fa0e4253c7`，仅改移动端 LiveActivity、相关回归用例及本文。既存未跟踪文件不参与。
- 不改：[当前频道分支](https://github.com/fish2018/webhtv/blob/01868851b506e95181ddb388734a79fa0e4253c7/app/src/mobile/java/com/fongmi/android/tv/ui/activity/LiveActivity.java#L1005-L1016) 在全屏直接收起列表，竖屏则由节目卡打开日期弹窗，不能解决全屏回看。
- 原样引入：[FongMi 选择逻辑](https://github.com/FongMi/TV/blob/230763ca99d8f99d25f7674d6845210d01cbd397/app/src/mobile/java/com/fongmi/android/tv/ui/activity/LiveActivity.java#L591-L595) 依赖 [getGuide 和播放控制器](https://github.com/FongMi/TV/blob/230763ca99d8f99d25f7674d6845210d01cbd397/app/src/mobile/java/com/fongmi/android/tv/ui/activity/LiveActivity.java#L465-L477)，没有本项目的分区触控、嵌入布局及双击换线。不是一个适合直接合入的独立补丁。
- 采用：复用 WebHTV 已有的节目面板与回看请求，打开节目单时不重新选台。多线路保留双击，单线路不增加等待。保留竖屏日期弹窗；不迁移跨日加载、播放器或时移状态机。
- 验收：全屏点击当前频道出现有内容的节目单，返回频道列表，双击不抢占换线，未来节目不响应，已播节目发出对应回看请求。回滚可单独 revert 节目单提交；已合并时对相应合并点使用 `git revert -m 1`。

## 验证

- 基线：在 `emulator-5556`（API 28）点击已有节目的当前频道，`before-fix.log` 记录节目单未出现。
- 修改：`LiveActivity.selectChannel` 只在手动点击当前频道时进入全屏节目单。打开时重绑当前频道数据；切台、切组、收起、返回及停止时取消延迟单击，避免与双击换线冲突。
- 上游验证：隔离包 `com.silent.android.webhtv.epg1230` 的 `MobileArmeabi_v7aDebug` 和 AndroidTest 均构建成功。`LiveEpgFullscreenDeviceTest.portraitToFullscreenGuideAndCatchup` 在同一模拟器执行，`OK (1 test)`，未跳过。
- 连续验证竖屏日期弹窗、全屏按钮、当前频道节目单、未来节目不触发回看、返回列表、换台、无节目收起、多线路双击与单击。检查第二频道节目标题、回看 URL 和本机 HTTP 请求的起止秒数；未验证外部节目源或音视频解码。
- 证据：`build/epg-1230/up-http-request-build.log` 和 `build/epg-1230/up-http-request.log`。仓库不变量在含同版源码和测试的 LF 隔离树通过；原生 Git Bash 环境的 `test_agent_verification.py` 通过 34 项。未改动第三方依赖或锁文件。

## dev3 合并与复测

- 上游已发布 `c40efaf9f909c6c88bebf8c27e8c777e74ebf45d`。从共同祖先提取等价补丁 `3a01940ad0aad3071b774e341f3735b08d08195a`，以其为第二父节点合入 `e355b28b528c9b3a275381cecc14b3ae7c4ba547`，排除两笔无关 MPV 改动。`onStop()` 同时保留原有倍速、画中画和新加的节目单回调清理。
- 下游完整应用与单独编译的节目单测试包构建成功。`emulator-5556` 上同一连续用例通过（17.199 秒）；API 28 退出时实测约 10 秒才销毁页面，仅将销毁等待从 8 秒调为 15 秒。脚本单测 45 项通过。
- 限制：完整 AndroidTest 编译在 7 个既有播放器和元数据测试类中出现 36 个错误，未改动这些类。覆盖安装上游隔离包时，Room 的 `History` 迁移校验未通过，使用本次隔离包的独立下游数据复测；不代表跨分支升级通过。
- 下游日志（`build/epg-1230/`）：`dev3-epg-final-build.log`、`dev3-epg-final.log`、`agent-dev3-path.log`；构建与迁移失败分别见 `dev3-build.log`、`dev3-epg-device.log`。

## beta 交付与真实源复测

- 以 `origin/beta` 的 `c8f97a7af45459405187cde53cd15f50692b30d5` 为基线，仅纳入节目单三文件，排除 dev3 的插件诊断改动。
- 5556 上使用独立安装的修复版，以日常源 `laobaitv` 的 `CCTV-2 财经` 实测：全屏单击当前台后节目面板可打开，屏内 10 条均为“暂未提供节目预告信息”的占位标题。真实回看未测试；正式包未覆盖。
- 实现沿用 WebHTV 现有节目单和回看链路，曾参照 FongMi 的 [FongMi/TV 提交 `230763ca`](https://github.com/FongMi/TV/commit/230763ca99d8f99d25f7674d6845210d01cbd397) 中当前频道的处理思路，未直接搬运代码。感谢 FongMi。
