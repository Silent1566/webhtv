# Android MDBList 多平台评分升级

**任务**：META-MDBLIST-20261224。用户直接请求为实施授权，不另行审批。
**目标**：对照 PC 最新评分改动，在 Android `dev2` 的统一元数据管线接入 MDBList 多平台评分，保持手机与电视一致。
**基线**：Android `886a251c3754f3de4b0742bff6bdc09297fdcf21`；PC 参考提交 `94e1e48f04786db6e8acf5404a10a32022d7db71` 与 `e54de0f199e549459aca37156f85927d027e39d3`（PC 工作区只读）。

## 依据与方案评估

- PC `DESIGN.md:683`、`apps/desktop-flutter/lib/core/mdblist_rating.dart`、`lib/services/mdblist_service.dart`、`lib/services/detail_rating_service.dart`、`lib/services/ui_preferences_store.dart`。
- [MDBList 官方 API / OpenAPI](https://api.mdblist.com/schema) 与 [官方文档](https://api.mdblist.com/docs)：`GET /{media_provider}/{media_type}/{media_id}/`（`tmdb/{movie|show}/{id}`、`imdb/any/{id}`），查询参数 `apikey`，HTTP 429 遵循 `Retry-After`。
- 采用 **WebHTV-adapted**：复用 Android `MetadataRepository` / `DetailMetadataSession` 与单次身份绑定合流，新增 8 个仅评分平台，扩展 `TmdbConfig` / `TmdbSourceDialog` / `MetadataPreferences` 与手机/电视/独立详情共享展示适配器 `MetadataRatingPresentation`。

## 实现摘要

- **模型与规则**：`DetailMetadata.RatingSource` 与 `MetadataFieldRules.Origin` 新增 `ROTTEN_TOMATOES`、`ROTTEN_TOMATOES_AUDIENCE`、`METACRITIC`、`TRAKT`、`LETTERBOXD`、`MY_ANIME_LIST`、`ROGER_EBERT`、`MDBLIST`（全部 `isRatingOnly == true`，不扩展 `DetailMetadata.Source` 身份集合）。`Rating` 扩展 `votes` 与安全 `url`（保留三参兼容构造器），新增 `RatingResult` 与 `DetailMetadata.ratingLinks`。
- **解析与网络**：新增 `MetadataRatingParser`（12 平台量纲归一、严格票数校验、品牌域直达链接清洗，OMDb 三平台解析）与 `MdblistService`（TMDB ID 优先、禁重定向防 Key 泄露、512 KiB 响应上限、按 Key+类型+ID 隔离的 128 条/1 天 LRU 缓存与并发去重、429 `Retry-After` 秒/HTTP 日期 60s 默认/600s 上限冷却、零密钥日志）；`OmdbService.ratings(JsonObject)` 保持旧接口兼容。
- **核心合流**：`MetadataRepository.withPlatformRatings` + `MetadataExternalRatings` + `MetadataAccess` 统一合流（MDBList 优先，仅在启用 OMDb 三家仍有缺分时补调 OMDb；不可用显式外部绑定不借用旧 TMDB 身份；策略/Key 变更即时失效）。
- **配置与迁移**：`TmdbConfig` 新增 `mdblistApiKey`（别名 `mdblistKey`），不进入 `isReady()`，瞬时订阅凭证导出时校验防泄露；`TmdbSourceDialog` / `dialog_tmdb_source.xml` 在 OMDb Key 下方新增独立带显隐切换的 MDBList Key 输入框与三语资源；`MetadataPreferences` 新增 `enabledRatingSources()` / `isRatingEnabled()` 与一次性存量非空评分规则迁移（保留原有排序、模式、空规则与未知 JSON 扩展，手动停用不复活）。
- **UI 展示与防裁切**：新增 `MetadataRatingPresentation` 统一 12 平台文案、配色、原生量纲格式化（含 MDBList 十分制兼容 0~100 折算）、逐平台开关过滤与安全外链合并（静态 MDBList 链 + 动态直达覆盖/追加，爆米花并入烂番茄）；适配 `TmdbHeaderView`、`TmdbDetailActivity`、`mobile/VideoActivity`、`leanback/VideoActivity`（外包 `HorizontalScrollView` 消除多卡单行裁切）与 `MetadataFieldRulesDialog`。

## 验证证据

- **Mobile 单元与 Robolectric 回归**（`/tmp/webhtv-mdblist-mobile-final.log`）：25 个测试类，**188 tests, 0 failures, 0 errors, 0 skipped**（`BUILD SUCCESSFUL`），含 `MetadataMultiPlatformRulesTest`、`MetadataMultiPlatformRepositoryTest`、`MetadataExternalRatingsTest`、`MetadataRatingParserTest`、`MdblistServiceTest`、`OmdbServiceTest`、`TmdbConfigMdblistTest`、`TmdbConfigEffectiveTest`、`MetadataPreferencesTest`、`TmdbSourceDialogLayoutTest`、`MetadataRatingPresentationTest`、`PlaybackMetadataRatingsTest` 等。
- **Leanback 单元回归**（`/tmp/webhtv-mdblist-leanback-final.log`）：21 个测试类，**166 tests, 0 failures, 0 errors, 0 skipped**（`BUILD SUCCESSFUL`）。
- **视觉验收**：Robolectric NATIVE 离屏截图 `/tmp/webhtv-mdblist-ui-captures/after-multi-platform.png`（960x270）已人工查看：11 平台单行 Flexbox 换行排版正常，原生量纲准确（`MDBList ★ 8.6/10`、`烂番茄 ★ 87%`、`爆米花 ★ 91%`、`Metacritic ★ 74/100`、`Trakt ★ 85%`、`Letterboxd ★ 4.2/5`、`MAL ★ 8.7/10`、`RogerEbert ★ 4.0/4`）。无改前同场景真实截屏，以 After + 增量说明归档。
- **仓库不变量与脚手架**：`python3 scripts/check_repo_invariants.py` PASS；`python3 -m unittest discover -s scripts/tests -p 'test_agent_verification.py'` 45 tests OK；`git diff --check` clean；`task_guard.sh check` PASS。
- **未验证项说明**：本机未配置真实 MDBList API Key，未打真实线上 MDBList 接口（全部网络路径经本地 `MockWebServer` 验证）；未在真机/模拟器安装 APK 做实机交互验收。既有基线失败（`DetailMetadataSessionTest`、`MobileMetadataWiringTest`、`TmdbDetailActivityLayoutTest`、`TmdbSourceCredentialWiringTest`、`NativeEnhancedPlaybackStyleFocusTest:221`）经核对均与本任务无关且存在于 HEAD，未修改。

## 回滚方式

本任务通过 `task_guard.sh finish` 生成单个原子提交与本地 annotated recovery tag；回滚该提交即可完整恢复。运行期 MDBList Key 留空不会发起任何 MDBList 请求，且支持逐平台或在线元数据总开关独立关闭。
