# C-CLICK-20261228 — 点播无线路时的自动恢复

## Recovery anchor
- 用户已确认：点选的内容优先自动播放，不让用户猜内核。上游 `6ef0db0ee823f683e88c36e17d37968ea14faefe` 先修，dev1 `3c14392a99af5e2f9b4897a60cde0b49959b856a` 后移植。
- 5561 的 17:48、17:50 两次详情无线路，17:52 第三次域名解析失败；四次手动切换重载的是 420 秒本地 H.264。Exo 硬切命中 MediaCodec.native_setSurface，属于不同阶段。
- 范围：手机与电视 VideoActivity、VodDetailRecovery 和测试、SiteApi/Result/SiteViewModel 详情错误、PlayerManager、三语提示。验收：有有效同片来源能继续，失败不重播旧片、不无限换源，保留用户配置及显式选集。
- dev1 定向移植自 `91db3a0dfc87a8bca9738d8b815ac17fb5f32705`（`recovery/C-CLICK-20261228/20261228194406-91db3a0dfc87`）；保留本地 TMDB、Origin、猫源动作、明确选集和用户回退约束。dev1 完成双端编译、手机 APK 打包和指定设备安装。
- dev1 验证：手机定向测试 46/46（恢复 7、显式选集 18、播放控制 12、回退 9）；仓库约束、45 项流程测试、上游检查点（0 错误及 0 警告）通过。
- 5561：安装包与本地 APK SHA-256 一致（`b50540229dd3f31464c7a22f7099047c2b8c66e3ee1d2f378d8b43b9c180806a`）。同一 420 秒本地 H.264 素材使用两个独立文件名：A 首帧 4783 ms、切换前进度 327848 ms；B 会话标识已切换，独立首帧 1849 ms，状态为播放，进度从 36511 ms 增至 78523 ms。
- 验证边界：本地切换走推送路径，不等于在线故障换源。原第三方故障条目与硬切 Surface 异常未在新包上重现；空线路、域名错误及候选过滤由 JVM 回归覆盖。
- 上游结果：手机定向单测 44/44（恢复 7、显式选集 16、播放控制 12、回退 9），电视 Java 编译通过。红灯复现首条线路为空仍会被选中，现仅对普通点播清除空地址。

## 行为边界和证据
- 手机、电视从 `beginDetailRequest` 隔离旧请求和队列；已持有的旧媒体在改写 intent 前停止并清除。回调检查当前请求、站点、条目与页面状态。
- `SiteViewModel.DetailLookup` 按站点健康排序，最多搜索 8 个允许快速搜索和换源的站点，单站 5 秒；串行验证至多 3 个候选，单个 3 秒，总计 10 秒。仅在 `VodDetailRecovery` 校验标题、已知年份和非空剧集后切换，不重复请求详情。
- 仅精确匹配手动 Exo 切硬解的 MediaCodec Surface 参数异常，遵守回退开关，不写偏好。外部搜索结果、片源可达性以及设备硬解行为不能由 JVM 测试保证。
- 测试记录：`/tmp/C-CLICK-20261228-up-first-red.log`、`/tmp/C-CLICK-20261228-up-final.log`。

## 决策
- 不改：空线路经过 checkFlag → startFlow，受解析、线路、搜索状态影响，未清理旧 spec。单换内核无新地址可播。
- 原样沿用上游：见上述上游基线 mobile/VideoActivity.java:1643,5004,6800,6872（相对 ui/activity），leanback:1462,4201,6269；SiteViewModel.execute 仅保留 ExtractException 的消息。单凭 id 去重会误删其他站的同编号。
- 采用：沿用原有搜索及播放器，不新增网络客户端；仅普通点播匹配，限时限次，按站点和条目排重，过滤标题或已知年份冲突；用户关闭自动换源、动作、显式选集及恢复会话走各自保护。切硬解遇 Android MediaCodec.setOutputSurface 专项失败才尝试现有软解兜底，参见 [Android API](https://developer.android.com/reference/android/media/MediaCodec#setOutputSurface(android.view.Surface))。
- 仅应用层，依赖/补丁/ABI 不变；无可用来源时不能凭空得到媒体，DNS 故障不等于设备断网。回退：各工作区分别 revert 本任务提交，以 `recovery/C-CLICK-20261228/*` 识别提交，不改远端。
