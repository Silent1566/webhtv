# pc-borrow-b1：Android 匹配、换源与临时倍速

基线：2026-12-20，Android `dev2` / `bb2246004a8a93cab2c4ee28ee9dd59829a06719`。用户已选「第一批：元数据 & 换源 & 倍速修复」。仅修改 App 层，不改播放器内核、协议、数据库和依赖；PC 工作树只读。

## 依据与取舍

| 证据（本地 Git 源码及测试） | 保持现状 | 直接移用 PC 版 | Android 方案与验收 |
|---|---|---|---|
| WebHTV-PC `625ab07b38a16f92c6f8df553715bbc2e899fc13` 的 `lib/core/tmdb_match_policy.dart`、`lib/services/tmdb_identity_service.dart`；Android `TmdbMatchPolicy`、`TmdbMatcher`、`TmdbDetailActivity.completeTmdbLoad`、`TmdbMatchCache.put` | 单集多清晰度误作多集，缺详情、平局或迟到的自动结果可能误选 | Dart 会话和持久化与 Android 不同 | 保留轻量详情与并发窗口、手选缓存锁；同一请求复用至多六个不同候选的详情。缺详情不靠单边正向证据加分，平局不取首项；明确类型、集数、分季冲突仍排除；完结老剧不靠近期结束日期加分。 |
| Android `TmdbMatcher.splitYearQuery`、`MetadataRepository.autoMatch` / `resolvePeopleScope` / `matchComments` | 片名尾带年份时可能漏配 | PC 的 TMDB 策略不能替代豆瓣/Bangumi 身份规则 | 原查询优先，仅未命中且有唯一可信尾年时拆年补查一次；歧义或成功均不再重试。仍严格验证片名、年份、来源、类型；手选、策略、取消及代次守卫保留。不更改手动搜索、TMDB 元数据 provider 或单独的推荐评分。 |
| WebHTV-PC `d477f971ff1b6e996cef46284997b993870ae314` 的 `lib/state/navigation_playback_state.dart`；Android `TmdbDetailActivity.getSourceSearchKeyword` | 站源后缀影响换源 | Flutter 播放目标模型不适用 | 详情手动/自动换源、站内快搜与全局搜索共用生效元数据片名。关停、空值、失效策略或未匹配时回退原名；不改来源身份、选集与历史。 |
| WebHTV-PC `aac97340f5a39ee0f55cd902d11d34265ce71fe3` 的 `lib/ui/player_controller.dart`；Android `PlayerManager.applySpeed`、`prepareExoAudioForSpeed`、`ExoSpeedRestoreState` | 长按暂时改写用户倍速，切换与回调可能沿用 | PC 的窗口和异步模型不处理 Android 媒体代次与网络保护 | `beginTemporarySpeed` / `endTemporarySpeed` 以管理器专属令牌配对；`getSpeed()` 保持常规倍率，展示读取临时倍率。结束、取消、失焦、后台、切集/换核和旧回调不得污染新会话；覆盖两端点播、内嵌、移动回看与电视投屏。 |

## 实现与审查结果

- `TmdbMatchPolicy` 对同一集多清晰度去重；缺详情仍利用搜索类型排除明确冲突。`TmdbMatcher` 公共 API 不变，新增包内共享缓存入口供 `TmdbUIAdapter` 的卡片、原关键词、清洗及 AI 查询复用；成功和失败身份都计入六候选预算。
- `TmdbDetailActivity.MatchDetailRequests` 在一次加载内按 `(mediaType, id)` 复用 Future，失败不重试、类型隔离、并发窗口仍为 3；赢家再加载完整详情。新加载使用新缓存，不跨页面持久化。手选代次与缓存身份守卫阻止迟到自动结果覆盖；换源仅替换查询词。
- 独立审查发现季年预筛会把请求失败或预算外候选当成不匹配：已在详情页及 `TmdbMatcher` 传播未知季年标记，在唯一候选/分差/smart 回退前停止自动选择。两项回归先红后绿，覆盖 strict/smart × 失败/第七身份超预算；第二轮只读复核确认缺口闭合。
- `MetadataRepository` 共享正文/照片、独立人物及豆瓣评论使用一次保守拆年重试；空格、圆/方括号及中文方括号尾年被识别，纯数字、冲突或多年份不扩搜。每次 I/O 前后验证当前策略、绑定、取消与请求代次。
- `PlayerManager` 分离常规与临时倍率，延迟 Exo 拒绝回调校验 player/engine/prepare/速度请求代次；恢复失败不把临时实际值写回常规倍率。内部音频重建的同步历史倍率回写保留临时令牌。五个 UI 入口保存原 manager/token，遥控 UP 在控制层拦截前释放，内嵌按 downTime 配对。
- `TmdbMatcherHantTest` 仅补本地 lite 假数据，保留原断言，避免测试使用假 apiKey 触发真实联网。没有外观/布局变更。

## 验证

只运行 Mobile / Leanback arm64 定向 JVM 回归与相关编译，未运行全 ABI/原生矩阵。最终输出保存在 `/tmp/pc-borrow-b1-integration-accepted.log`，逐类计数保存在 `/tmp/pc-borrow-b1-integration-counts.json`。

| 验证 | 结果 |
|---|---|
| Mobile arm64 最终整合（31 类，含匹配、手选/换源接线、元数据/provider/session、播放器/手势） | 405 tests，0 failures / errors / skipped |
| Leanback arm64 最终整合（25 类，共享逻辑与电视编译） | 313 tests，0 failures / errors / skipped |
| 仓库不变量 `python3 scripts/check_repo_invariants.py` | PASS |
| `python3 -m unittest discover -s scripts/tests -p "test_agent_verification.py"` | 45 tests，OK |
| `git diff --check`、task_guard 范围检查 | PASS |

红绿证据：`/tmp/pc-borrow-b1-match-red*.log` / `match-shared-final.log`；`year-red.log`（87/15）/ `year-green-final.log`（165/0）；`speed-red.log`、`speed-rebuild-red.log` / `speed-final-rebuild-verified.log`（53/0）；`inline-key-red.log` / `detail-finish2.log`；`season-unknown-red.log`（2/2）/ `season-unknown-green.log`（74/0）。这些是本机临时日志，不作为仓库文件提交。

### 既有失败的范围处置

用户已明确选择「只交付第一批，旧失败留后续」，不修复无关行为或改写失效断言。因此只声明上述定向回归通过，不声明全套测试通过。共确认 28 项既有失败：

- 详情/适配器/预取 11 项：`detailFocusableButtonGroupsUseExplicitDpadNavigation`、`searchResultKeywordFlowsIntoBothTmdbAutoMatchPaths`、`earlyPersonalAiCacheRendersBeforeAsynchronousRatingEnrichment`、`episodeDetailDismissRestoresLongPressedCardFocus`、`tmdbEpisodeDataIsBoundBackToSourceEpisodesAndRefreshesByDataSeason`、`unmatchedTmdbDetailUsesAppWallpaperBackdrop`、`episodeDetailUsesLongPressedCardMappingForManualSeason`、`colorfulDetailDoesNotKeepPlaybackServiceBoundBetweenEpisodeLaunches`、`detailLoadsPersonalAiCacheBeforeSlowMediaBlocksFinish`、`detailSwitchInvalidatesTmdbBeforeCachedDetailCanApply`、`tmdbDetailPrefetchStartsBeforeTheSiteDetailRequest`。已在临时目录对原始 HEAD 单独运行并复现，证据 `/tmp/pc-borrow-b1-baseline-assertions.log`。
- 原生播放页 10 项：`manualTmdbMatchReloadsCrossSourceHistoryInBothNativePlayers`、`playbackControllerUsesBoundSessionTokenAndSurvivesControllerSetupFailure`、`videoPlayerResultsKeepMergedAudioMetadata`、`updateVodOnlyReplacesHistoryWhenKeyChangesAndAlwaysSyncsAfterReplace`、`leanbackPlaybackLoadingIgnoresStaleReadyBeforeNewPlayerStarts`、`mobileAudioLifecycleKeepsStageStateInSync`、`playbackExitRejectsLateConnectionsAndClearsOnlyItsOwnNavigationCallback`、`mobileSaveHistoryKeepsRecordWithoutMergeDeletingSource`、`manualPlaybackModeMovesFocusToEpisodesAndShowsCover`、`leanbackPlaybackEpisodeRangeButtonsApplyOnFocusAndHandleClick`。失败日志 `/tmp/pc-borrow-b1-speed-green-regression-2.log`；相关生命周期、历史、焦点与选集方法体同 HEAD，未修改这些行为。
- `DetailMetadataSessionTest` 6 项：队列夹具只消费一次 UI 任务，消费的是原有 onResolved 空操作，随后读取空 renders；session 源码和测试均未改。证据 `/tmp/pc-borrow-b1-year-sessions.log`；Comments/People session 回归通过。
- `PlayerManagerLifecycleSourceTest.releasedEngineClassificationIsNullSafeForLateCallbacks` 1 项：精确文本未包括 HEAD 已有的 timeshift 分支；当前 `isLive/isVod` 与 HEAD 相同。对照 `/tmp/pc-borrow-b1-lifecycle-baseline.log`，首次整合 406 项中的唯一失败；其余三条生命周期测试已纳入最终矩阵。

## 未覆盖与回滚

未安装 APK 或做设备实播，尚需真机确认：同名剧手选与迟到结果、带年标题的外部元数据及换源、1.5x 常规速度长按后松手/取消/切集/换核/失焦、音频隧道及回看/投屏的实际恢复。自动化通过不替代这些设备检查。

无数据迁移。出现错绑或倍速残留时，整笔 `git revert` 本任务提交，再按同一定向矩阵复验。使用 task_guard 生成的唯一 `recovery/pc-borrow-b1/...` 本地注释标签定位任务版本；不 push、不重写历史。

## Recovery anchor

目标与边界：仅第一批 Android App 层；23 个声明路径，基线无用户脏文件。`task_guard` 为离线 Hant 假数据扩一文件时仅接管本任务改动，PC 始终只读。
完成：三个实施子项（match 3/3、year 1/3、speed 2/3）已冻结并经主代理复核；独立审查 2 轮，唯一新增季年问题已修复；两端最终 405 + 313 项通过。
风险处置：28 项既有失败按用户选择留后续；真机实播未做；无尚待合入的源码改动。
收尾：最终仓库/范围检查已通过；使用 `task_guard.sh finish` 原子提交及本地恢复标签，不 push。恢复会话先检查 guard 的 finished 记录和 `recovery/pc-borrow-b1/...` 标签，勿重复提交；后续只做另行安排的真机验证或旧失败任务。
