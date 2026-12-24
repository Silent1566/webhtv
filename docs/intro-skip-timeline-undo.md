# intro-skip-timeline-undo · Android 片段标记与同集撤销

2026-12-23，用户已同意 Mobile / Leanback 对齐 PC 七类标记，包含自定义取色、重置和可关闭的防误跳。基线 `dev2` / `741a749bf7ff534936d869f48c5055eddfdb7c20`，仅应用层。

## 选择与证据

- 不改：`app/src/main/java/com/fongmi/android/tv/player/IntroSkipPlayback.java:333-437` 的自动与确认共用跳转，`IntroSkipKinds.java:77-81` 仅展示结果；不能查看区间或纠正误跳。
- 原样移植不合适：WebHTV PC beta `14fb66058553718aae88cf6fee7bccc2080c66fd` 的 `apps/desktop-flutter/lib/core/skip_segment_colors.dart:6-38`、`core/skip_plan.dart:415` 和 `ui/player_overlay.dart:487,799` 定义七色、手动覆盖和独立高亮，Flutter 鼠标悬停不适用于遥控器。[Koreplay build 20](https://github.com/ingriddaleusag-dotcom/Koreplay-site/releases) 仅作为同集五秒撤销体验参考，无需跳前等待。
- 选用 Android 适配：共享 `CustomSeekView`，保留 [Media3 DefaultTimeBar](https://developer.android.com/reference/androidx/media3/ui/DefaultTimeBar) 的输入、进度及缓冲。按实际轨道宽度显示彩条，拖动显示类型。复用 `theme/ThemeColorPickerDialog.java:37` 的 HSV 与十六进制输入。`bean/History.java:1208-1211` 片尾是距末尾时长，不当作绝对位置。
- 标记和撤销独立选择；为保留旧版默认不请求远端的行为，两项默认关闭。仅开标记时允许查询当前集，不触发自动跳转或邻集预热。撤销仅限自动模式同集有界 seek，使用单调时钟，过期、切集、失去播放所有权均不得回跳；不删除本集已处理标志。

## 验收与回退

两种 flavor 验证：七类独立持久化及恢复默认、手动覆盖与开尾区间、未知时长和切集无残留、仅显示不跳转、同集五秒内仅可撤销一次。手机触摸、TV 确认键；保留原有提示及确认模式。关闭两项回到旧行为；代码回退用 git revert 本次单独提交，无数据迁移。

## Recovery anchor

保护 `.local/`，不改 PC 或依赖。已完成并通过以下检查：
- Mobile / Leanback 定向单元测试（`IntroSkip*Test`、`SettingPlaybackDefaultsTest`）各 65 项通过；后续补充真实取色弹窗、触摸撤销与跨集失效用例后，`IntroSkipViewTest` 双端各 6 项通过。
- `python3 -m unittest discover -s scripts/tests -p test_agent_verification.py` 在 Git 工具链和 UTF-8 下 45/45 通过。
- `python3 scripts/check_repo_invariants.py` 仅在 24 个既有第三方文件因 Windows CRLF 换行报 sha256 不一致（Git `HEAD` 与去 CRLF 后 24/24 一致），未改动这些文件。
- 尚未在真机或模拟器实测屏幕观感与遥控器焦点，已说明风险。
