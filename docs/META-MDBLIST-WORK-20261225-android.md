# Android MDBList 作品来源（META-MDBLIST-WORK-20261225）

用户要求按 `/home/maple/orca/webhtv-pc` 最新改动升级，直接任务即实施授权。基线 `dev2`：`486de363a287f8b77b3f078bac73573f1ff27227`，PC 只读 `894312e573cd74f91c6cda222399ed47077a857b`。

## 依据与决策

- **不变**：Android [评分检查点](META-MDBLIST-20261224-android-ratings.md) 已有可选 Key、按平台评分和限流，但 `MetadataFieldRules.supports` 禁止作品字段使用 MDBList，现有响应其余内容丢失。
- **直接照搬 PC**：`apps/desktop-flutter/lib/core/meta_pipeline.dart:144-200,231`、`core/mdblist_metadata.dart:6-78`、`core/source_meta_resolver.dart:74-166`、`services/mdblist_service.dart:78-188` 给出优先级、清洗与共享请求。Flutter 的字段、身份和页面生命周期与 Java 不同；直接增加匹配源会错误使用其它平台的数字 ID。
- **采用 Android 适配**：复用 `DetailMetadataSession`、`MetadataRepository.resolve`、`MdblistService` 和 [MDBList API](https://api.mdblist.com/docs) 详情响应。标题、简介、海报、背景、年份、类型、地区按 Android 现有粒度排序，默认在站点前；不改旧的显式选择，不新增 PC 独有的展示栏。相关视频沿用 Android 原生 TMDB，MDBList 预告片按需勾选，优先或聚合去重。多人、评论、剧照、搜索与选集身份不扩展。

## 实施与验收

1. 测试先覆盖字段可选性、保留显式空规则、资料和评分独立、优先和回退、语言隔离与不安全链接。
2. 共享同一作品/Key/语言的请求及限流，使用明确类型的 TMDB 或可信 IMDb。无 Key、无身份、关闭、手动换源与迟到响应均不能污染原资料或匹配。
3. 在手机、电视及独立详情复用已有入口与视频展示；定向跑两端 ARM64 单测、仓库不变量和脚手架测试。
4. 回滚：撤销本任务原子提交，旧版忽略不支持的字段；运行时可随时取消来源或清空 Key。

## 验证结果

- ARM64 Debug 定向测试：手机 139 项、电视 138 项，均无失败和跳过。覆盖字段和旧配置、模拟 HTTP 快照/语言/限流、可信身份和站点禁用、会话换源、视频显示与回退。
- 评审修正：站点禁用优先于凭证缺失；没有回调的会话不再插入空 UI 任务；来源切换时先撤旧资料，且同播放 key 切回原生来源也重绑。
- `check_repo_invariants.py`、45 项 `test_agent_verification.py`、`git diff --check` 通过。未执行真实 MDBList Key 联网或设备播放验收。
