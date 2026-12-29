# intro-skip-sources-native · 片段来源与影视原生匹配

2026-12-23 · dev2 · `70ad96291c5b11ac6aae9eb82bd238af862231e2`。用户指定手机与电视按片段排序，影视原生有 TMDB 配置时也应查询；不改变详情模式。

## 取舍和边界

- 不改：`VideoActivity.java`（mobile:9436–9516、leanback:9545 起）只用详情适配器或 Intent 身份，影视原生没有两者时不会发查询。5556 该模式下已有连续起播而无 query start 的日志；原有注入片段验证不覆盖身份解析。
- 照搬 PC beta `14fb66058553718aae88cf6fee7bccc2080c66fd` 的 `apps/desktop-flutter/lib/ui/intro_skip_options_page.dart:234–265` 只有总开关；直接启用完整详情会改变原生交互。
- 采用 Android `metadata/MetadataFieldRules.java:39–132` 的按项覆盖思路，三个真实来源全局启停排序，七类可单独覆盖、恢复跟随。`service/IntroSkipService.java:181–276,342–442,915–943` 确定身份和能力限制；并发取回后按类型选择有效候选，保留有界落点优先及跨类去重。原始缓存按可用来源隔离，纯排序不重复联网；当前片段、预载和高亮同一规则。
- 复用手动绑定、来源内嵌身份和 `ui/helper/TmdbMatcher.java:58–104`，按元数据规则选用可用身份，不把豆瓣或 Bangumi 数字当 TMDB ID。依据 `setting/TmdbSitePolicy.java` 和 `bean/TmdbConfig.java:109` 限制网络。原生只做后台身份补全，不初始化 TMDB 详情、改历史、改变播放或为未开启功能的用户增加查询。

## 验收与回退

验证优先级、分类型开关、缺失回退、异步过期保护、影视原生有效身份与分季、两端设置持久化。单次提交可 git revert；新增偏好独立版本化，旧版本忽略。

## Recovery anchor

保护 `.local/`，不改 PC、原生库和构建依赖。已完成并通过以下验证：
- Mobile (`testMobileArm64_v8aDebugUnitTest`) 定向回归 85/85 通过（含 `IntroSkipSourceRulesTest` 5、`IntroSkipSourcesDialogTest` 4、`IntroSkipIdentityResolverTest` 8、`IntroSkipServiceTest` 34、`IntroSkipPlaybackStateTest` 11、`IntroSkipViewTest` 6、`IntroSkipActivityWiringTest` 4、`IntroSkipEnhancementTest` 1、`SettingPlaybackDefaultsTest` 12）。
- Leanback (`testLeanbackArm64_v8aDebugUnitTest`) 同组定向回归 85/85 通过。
- `VideoActivityLayoutTest` 中 intro-skip 接线测试通过。
- `python3 -m unittest discover -s scripts/tests -p 'test_agent_verification.py'` 在 Git PATH + `PYTHONUTF8=1` 下 45/45 通过。
- `python3 scripts/check_repo_invariants.py` 仅存在 24 处既有第三方文件 Windows CRLF 换行哈希差异（零非哈希错误），未修改第三方文件。
- 尚未在 5556 模拟器安装新版 APK 复测真实网络片源匹配，已留作交付后验证说明。
