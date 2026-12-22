# PR678-KEEP-RESUME — 收藏续播与历史删除隔离

[问题 #561](https://github.com/Silent1566/webhtv/issues/561) · [原 PR #678](https://github.com/Silent1566/webhtv/pull/678) · [Room 的显式迁移与测试](https://developer.android.com/training/data-storage/room/migrating-db-versions)

## 选择与边界

- 不改：`app/src/main/java/com/fongmi/android/tv/bean/History.java:274-290` 查不到历史时不能恢复收藏进度；清空后 #561 仍在。
- 原样合入：原提交 1d3a841906e1fdf8ab55eff0910b195ea4add103 的 `Keep.mirrorProgress` 对短键截取错误，`VideoActivity.checkHistory` 把聚合搜索当收藏入口，额外的缓存和恢复写库绕过删除语义。`Migrations.MIGRATION_49_50` 与 #679 冲突。
- 采用已确认的适配方案：基于 b5ff557e1c0ffaf25176e600e00cee61a4b6fcc1 保留其 `AppDatabase` v50、`HistoryDeletionEvent` 和 WebDAV 迁移，原作者提交作为另一父节点。只给点播收藏新增进度；不引入全局缓存、不改变搜索或追更行为、不替用户合入 main。

## 实施与验收

1. 先测后改。以 Room 50 导出表验证 50→51 幂等升级、同配置长短键回填、空历史及直播隔离。使用编译器导出 51，确认 50 未改。
2. 在已接受的 History / PlaybackProgressWriter 写入中同步已有收藏，新增收藏以已有进度初始化。验证切集、同集零值、反向拖动、取消收藏、历史删除和卡片差异。
3. 双端 KeepActivity 使用独立入口；VideoActivity 与 TmdbDetailActivity 保持显式续播及正常历史优先，仅在收藏入口无历史时读收藏，不用历史引用传递临时对象。验证搜索隔离、无痕和详情转播，双端构建、定向单测、仓库两项门禁。

## 回退

合并前保留原分支提交；集成后按第一父节点反向撤销功能。已升级的设备不得强降库或清库：保留 v51 表结构和迁移、停用读写路径，必要时用验证过的升级前备份恢复。

## Recovery anchor

目标：#561 清历史后仍可从收藏续播。基线和提交见上。`Keep` / `History` / `PlaybackProgressWriter` 维护收藏快照；两端 `VideoActivity` 和 `TmdbDetailActivity` 只透传当前播放键。迁移与写入共用 `Keep.alternateKey`。仅恢复另一季以处理删除时，不覆盖收藏。

- 原迁移在标准 v50 表、短收藏键和长历史键的组合下把「第05集 / 45000 ms」回填为「空 / 0」。新 `KeepProgressMigrationTest` 覆盖该场景、反向键、相邻配置、直播、较新记录和二次执行。v50 导出保持原样，Room 生成 v51 仅扩展 Keep 的 11 列。
- 定向 Debug 验收：`testLeanbackArmeabi_v7aDebugUnitTest` 124 项、`testMobileArm64_v8aDebugUnitTest` 21 项，均通过且无跳过。包括内存 Room、清空与重建隔离、无痕、季和媒体身份、切集、重复键、卡片、新 Intent 与显式选集。仓库 invariants 和 45 项自动化门禁通过。
- 未在设备上实播，未打包正式版。真机复核：同剧观看后收藏，清空历史，普通搜索不恢复收藏进度；从收藏走原生或 TMDB 详情，应恢复原集和时间点，换集后应显示新集。
- 发布边界：保留原作者提交，下一步只允许快进更新 #678 的原分支并复核 CI；由维护者手动创建合并提交，不 squash。
