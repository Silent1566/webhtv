# SHORT-DRAMA-PANELS · 手机端剧内操作

用户选择「看一部剧，上下滑换集」。保留短剧站点直达、换源后仍按短剧显示、剧内进度和现有上下滑；普通点播、TV、推荐流、播放内核与预加载不在改造范围。基线 `e472d327ab7e534aabd1b667b96f742e6ae2400a`。

## 选择与依据

- **不改**：录屏约 8.71、12.13、13.96 秒面板由顶部跳到底部；竖屏设置首屏主要是内核/屏显，常用倍速需滚动。`VideoActivity.onSetting` 和 `onEpisodes` 已有短剧会话，可复用。
- **直接引入上游或另建播放页**：用户给的[站点](https://github.com/ingriddaleusag-dotcom/Koreplay-site/blob/7103ae8c63a47a1cb93bfe2160422ca21452bab1/README.md#L3-L18)指向另一个 [Android 工程](https://github.com/ingriddaleusag-dotcom/Koreplay/blob/50c960eaa1043f6338b7eb1fe3a71f27a4e85518/README.md#L45-L61)。其[推荐流](https://github.com/ingriddaleusag-dotcom/Koreplay/blob/50c960eaa1043f6338b7eb1fe3a71f27a4e85518/app-mobile/src/main/java/com/github/tvbox/osc/mobile/ui/shortdrama/ShortDramaScreen.kt#L278-L317)滑动换剧，与[剧内滑动换集](https://github.com/ingriddaleusag-dotcom/Koreplay/blob/50c960eaa1043f6338b7eb1fe3a71f27a4e85518/app-mobile/src/main/java/com/github/tvbox/osc/mobile/ui/shortdrama/ShortDramaPlayer.kt#L555-L568)分开。无需为后者引入推荐队列、Compose、限定内核或复制 AGPL 代码。
- **采用 WebHTV 适配**：在现有手机端会话传递短剧标记。按[面板分层](https://github.com/ingriddaleusag-dotcom/Koreplay/blob/50c960eaa1043f6338b7eb1fe3a71f27a4e85518/app-mobile/src/main/java/com/github/tvbox/osc/mobile/ui/shortdrama/ShortDramaPlayer.kt#L751-L802)与[分段选集](https://github.com/ingriddaleusag-dotcom/Koreplay/blob/50c960eaa1043f6338b7eb1fe3a71f27a4e85518/app-mobile/src/main/java/com/github/tvbox/osc/mobile/ui/shortdrama/ShortDramaPlayer.kt#L1138-L1169)借鉴交互，独立实现。复用原有速度事件与历史记录，短剧预设排首位；选集竖屏底部、横屏右侧，按 30 集固定分段，保留选中态及正倒序。

## 风险与验收

- [Material 1.14.0](https://github.com/material-components/material-components-android/blob/1.14.0/lib/java/com/google/android/material/bottomsheet/BottomSheetBehavior.java#L636-L668) 首次排版与动画中的坐标处理不同。测已附着窗口的首帧与稳定态，不只测最终静止；旋转/缩窗不得越过父边界。
- 重开设置不先冲到顶部，倍速与其余设置均可达；选集段界、倒序、尾段及当前集正确，小窗口不溢出，返回先收面板。普通播放保留旧次序与分段；不改变短剧滑动手势。
- 回退：撤销本任务提交即可。无数据迁移、依赖升级或站点协议变更。

## Recovery anchor

- 已批准手机端完整方案。`VideoActivity.onSetting/onEpisodes` 传递短剧会话标记；`ControlDialog` 在窗口展示前配置面板，`PlayerSheetLayout` 避免重测时重复展开。`dialog_control.xml` 仅在短剧中前置倍速。
- `EpisodeListDialog` 竖屏贴底，空间不足时扩到可用高度；横屏有界贴右。`EpisodeGroupAdapter` 和 `EpisodeRangePolicy.buildFixed` 按 30 集切段。仅对短剧倒序换算季切片下标，保留全局集号和原选集回调。剧内上下滑、普通视频及 TV 交互不变。
- 离线验证：8 组 55 项通过，无跳过。涵盖首次布局、重测后连续 40 次采样、倍速顺序与文字、正倒序、关闭面板和普通/TMDB 分段。两种小窗回归均先复现网格高度为 0，修后断言完整集数按钮可见，并验证按钮回调收到原集。
- 复现截图：设置 `WEBHTV_DRAMA_PANELS_CAPTURE_DIR` 为已有可写目录，运行 `ControlDialogLayoutTest` 和 `ShortDramaEpisodeListDialogTest`。设置 400×850（窗口附着后截图）、选集 360×700 与 850×400、小窗 240×245 与 320×330（含季栏）。小窗有同条件前后对照；原设置录屏没有同条件基线，截图不代表真机动画。
- 已构建并安装手机端 Debug 到 `192.168.50.3:5559`，设备 APK 校验和与本地一致，未启动应用。后续可用超过 30 集的同一部剧复测反复打开设置、换源后上下滑和横竖屏重开选集；安装成功不等于真机开合动画和触摸已验收。

## 后续调研：短剧横竖屏策略（仅作参考，未实施）

- [微信小程序短剧播放器 §4.4、§4.11](https://developers.weixin.qq.com/miniprogram/dev/platform-capabilities/industry/videoplayer.html)：`CLICK_LANDSCAPE_BUTTON` 只对符合横版宽高比的剧集出现，文档另列横屏返回和退出横屏 API。这是用比例决定是否提供横屏入口，不等于按比例强制转屏；该事件说明没有公布具体阈值。
- [网易 MuMu 对红果的适配说明](https://mumu.163.com/help/20261029/win-0011.html)：手机模式用竖屏分辨率启动，可随红果横、竖剧场自动适配窗口画面；另有用横屏分辨率启动的平板模式。这是模拟器里的适配证据，不能据此断言红果原生 App 按逐集解码尺寸自动转屏。
- [ReelShort 开发者的商店说明](https://apps.apple.com/us/app/reelshort-stream-drama-tv/id1636235979)主打竖版内容，没有公开横版片源的转屏规则。[抖音开放平台短剧插件](https://developer.open-douyin.com/docs/resource/zh-CN/mini-app/develop/industry-plugin/playlet-plugin/playlet/playlet-extension)的 `objectFit` 在竖屏场景默认 `cover`、横屏场景默认 `contain`；其[播放器组件](https://developer.open-douyin.com/docs/resource/zh-CN/mini-app/develop/industry-plugin/playlet-plugin/video-player)还允许配置全屏按钮和全屏方向。这些是组件能力，不是抖音客户端自动转屏的证据。
- 对 WebHTV 的建议：混合片源默认保留用户的朝向；明确横版时按比例完整显示，并复用现有按钮提供横屏入口。换集、换源不覆盖用户主动选择；尺寸未知或近方形时不主动转。若将来有可靠的横版剧场入口，可单独评估直进横屏，不必让每次尺寸回调决定屏幕方向。
