# pc-borrow-b2：历史详情错配重验、网盘改链找回与搜索文件夹/多篇章切换

基线：2026-12-20，Android `dev2` / `c715ae119f2f1774a281bfb6e25a24079f6da5ab`。用户已选阶段二范围：「历史错配重验/网盘改链找回 + 网盘文件夹/多篇章切换」。仅修改 App 层，不改播放器内核、协议、数据库和依赖；PC 工作树只读。

## 依据与取舍

| 证据（本地 Git 源码及测试） | 保持现状 | 直接移用 PC 版 | Android 方案与验收 |
|---|---|---|---|
| WebHTV-PC `905e9b98df690e5fc8f600e5267e3293e38c7438` 的 `lib/core/history_share_detail.dart`；Android `TmdbDetailActivity` 历史进详情加载链路 | 历史网盘分享改链指向其他作品时，详情页直接展示错片且可能把旧进度套用到错误剧集 | Dart 的 `Vod`/`TmdbIdentity` 与 Flutter 导航状态与 Android 不同 | 新增 `HistoryShareDetailPolicy`：按已声明 TMDB 身份（优先）或去尾年归一化片名+年份校验作品匹配；历史入口加载详情若发现错配，在原站搜索唯一可信作品目录/条目重绑，严格清空旧进度不迁移。 |
| WebHTV-PC `561e1a98fe73606f1e3af10b971d5e000b7bbf13` + `b49b877d4ebffb028009ac143d25e6525875fbf5` 的 `lib/core/source_swap.dart`；Android `TmdbDetailActivity.onInlineSearchItemClick` 与 `Flag` 线路展示 | 站内快搜点击 `vod_tag=folder` 文件夹条目直接调 `detailContent` 失败；网盘多篇章子目录线路无稳定编号排序与清晰篇章名 | Flutter 的 `SwapLineGroup`/`ShareChapterStrip` 依赖 PC 外部线路合并模型，Android 已有 `FolderActivity`/`VodActivity` 目录浏览 | 站内快搜点击 `item.isFolder()` 时按 flavor 路由到 `FolderActivity`（Mobile）或 `VodActivity`（Leanback）；新增 `ShareChapterPolicy` 识别多篇章嵌套路径、按篇章号/首集号稳定排序显示并提取去冲突叶子名，不改原 `Flag` 播放路由。 |

## 实现范围

- `app/src/main/java/com/fongmi/android/tv/history/HistoryShareDetailPolicy.java`：历史详情作品匹配评分、原站唯一可信目录/条目找回、恢复目录条目错配过滤。
- `app/src/main/java/com/fongmi/android/tv/ui/helper/ShareChapterPolicy.java`：网盘多篇章判定（目录进入/直搜嵌套路径+多编号）、篇章号解析（数字前缀/中文篇章卷/季号）、同类编号稳定重排与叶子名去冲突。
- `app/src/main/java/com/fongmi/android/tv/ui/activity/TmdbDetailActivity.java`：
  - 历史入口详情加载后执行 `HistoryShareDetailPolicy.matchesWork` 校验，错配时单次原站搜索找回唯一可信条目并清除旧进度绑定；
  - 站内快搜 `onInlineSearchItemClick` 对 `item.isFolder()` 路由至 `FolderActivity`/`VodActivity`；
  - 线路展示对多篇章网盘资源应用 `ShareChapterPolicy.sortDisplayChapters`。
- 单测：`HistoryShareDetailPolicyTest`、`ShareChapterPolicyTest`、`TmdbDetailHistoryShareFolderWiringTest`。

## 验证计划

- Mobile / Leanback arm64 定向 JVM 回归（新增 3 个测试类 + 既有 `TmdbDetail` / `History` 相关测试）。
- `python3 scripts/check_repo_invariants.py` 与 `python3 -m unittest discover -s scripts/tests -p "test_agent_verification.py"`。
- `git diff --check` 与 `task_guard.sh check`。

## 未覆盖与回滚

- 本次仅做 JVM 单测与源码接线验证，未在真机/模拟器安装 APK 做真实网盘改链与多篇章实播，需后续设备验收确认。
- 无数据迁移。出现异常时整笔 `git revert` 本任务提交，并使用 `recovery/pc-borrow-b2/...` 本地注释标签定位。

## 验证结果

| 验证 | 结果 |
|---|---|
| Mobile arm64 定向单测（`HistoryShareDetailPolicyTest`、`ShareChapterPolicyTest`、`TmdbDetailHistoryShareFolderWiringTest`） | PASS（12 tests，0 failures / errors / skipped） |
| Leanback arm64 定向单测（同上 3 类 + 电视端编译） | PASS（12 tests，0 failures / errors / skipped） |
| `python3 scripts/check_repo_invariants.py` | PASS |
| `python3 -m unittest discover -s scripts/tests -p "test_agent_verification.py"` | 45 tests，OK |
| `git diff --check`、`task_guard.sh check` | PASS |

日志保存在 `/tmp/pc-borrow-b2-tests.log`（本机临时日志，不入库）。

## Recovery anchor

- 目标与边界：阶段二 App 层 7 个声明路径，基线无脏文件，PC 工作树只读。
- 当前状态：实现与双端定向回归、仓库不变量检查均已通过，经 `task_guard.sh finish` 原子提交并生成 `recovery/pc-borrow-b2/...` 本地注释标签（不 push）。
