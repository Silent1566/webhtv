# C-UPSTREAM-SILENT1566-20261225 · dev1 合并 Silent1566

## Recovery anchor

- 目标：将上游第二父 `13605be1e18e631bfc884ee0564e2e034efc2dbe` 合入本地 `dev1` 第一父 `d0d9b5a3128b92b2251f4316cdbe4382f93d70f0`；共同祖先 `8cce198ad439b72023508eeb2fbf1dfc8533dd15`。2026-12-25 通过 Git 与 GitHub 提要核对；不推送。
- 当前工作树原本干净；守卫限定上游路径与本文。验收：冲突与空白检查、仓库强制检查、双端定向编译测试和正确双父；回退：`git revert -m 1 <merge>`。
- 已合并并通过定向验收；双父提交和本地恢复标签由守卫生成。

## 选择与依据

- 不变：遗漏多个 D-pad 失焦、误关闭与备份失败保护。
- 原样采用冲突文件：覆盖 dev1 目标 SDK 28 的请求策略、备份进度及自动备份，以及玻璃焦点环和 loadHost 转发。
- 适配：按目录分支保留原布局和 loadHost，仅增加焦点能力；采用上游滚动/焦点修复。保留原手动与自动备份调度和 -partial 命名，引入权限预检、临时文件保护和失败反馈；保留已经具备的 Manifest 权限与旧目标 SDK 请求策略。
- 一手证据：[最新合并](https://github.com/webhtv/webhtv/commit/13605be1e18e631bfc884ee0564e2e034efc2dbe)、[备份修复](https://github.com/webhtv/webhtv/commit/2ff4cdb801984a635a069039732373d2bb155831)、上游 LocalBackupTest / DanmakuDialogFocusTest、dev1 StoragePermissionPolicyTest / BackupPermissionRegressionTest；此范围无原生依赖或性能基准变更。

## 上游提交（从旧到新）

- `2ff4cdb801984a635a069039732373d2bb155831` fix(backup): 修复 Android 11+ 电视端本地备份存储权限与删除失败反馈
- `d3f20f3afa6ed69f57498c55334aaa39e7fad31d` fix(leanback): keep danmaku picker toolbar focus visible and intact in touch mode
- `cea402c0fa4ab387edd27a9a7ffcc9e0b1d884db` fix(leanback): keep danmaku dialogs open on remote-associated outside touches
- `17396faca62bd0d942da337e67a2a712badb6080` fix(leanback): keep danmaku settings focus visible across remote and touch input
- `5885a2c94c965527f1d40a5abc8ca25d4e917252` fix(leanback): outline the focused danmaku slider instead of its header
- `17b5b2f97fb2da30ec19926b7faa3e101853f3d0` fix(tv): keep focused danmaku setting control and header in viewport
- `fa3ff1efd4e83f69d9c88fe491c06b2fd7284081` fix(tv): keep danmaku setting focus visible after scroll and layout changes
- `eca7b6b7e6311ab1aac1b82b9c1efc259f0c1de7` fix(tv): prevent danmaku focus bouncing after dpad scroll
- `b8f68ad5830b270d9efeb59abdfc2baac3e9f524` fix(leanback): keep danmaku D-pad focus through late scrolls
- `13605be1e18e631bfc884ee0564e2e034efc2dbe` 合并远端 Silent1566 最新代码，保留电视端弹幕设置焦点修复

## 验收

- ARM64 Debug 双端 Java 与测试源码编译成功。电视端 64 项通过（含 21 项弹幕焦点用例）；移动端 42 项通过、1 项按 TV-only 条件跳过；无失败或错误。完整日志：`app/build/silent1566-sync/android-verified.log`。
- 仓库不变量、治理检查与 45 项代理验证脚本测试通过；检查暂存范围、冲突标记和空白均通过。
- 合并时修正 XML 重复属性及恢复列表所需的 Path 导入；保留工具栏原样式。备份回归验证了拒绝权限错误回调、原归档保留、目录保护和删除失败反馈。
- 中文夜间模式 600×760 dp 的电视弹幕设置合并后截图见 `app/build/reports/danmaku-ui/`；没有可靠同场景的合并前截图。已检查外观页；未进行真机遥控复测。
- 此任务未推送，也未合并不同来源的 `origin/dev1` 提交。

## Checkpoint: beta PR

- `origin/beta` 最新 tip：`00434cd31b7554f0277578725d327b406257c1c0`，包含 PR #689 和 #690；已将其合入本地 `dev1`，无冲突。
- 本次净新增 beta 改动：移动端键盘弹窗可见性、原生视频回退设备测试及配套主题/布局变更；保留本地弹幕焦点、备份和权限适配。
- 审查：`beta-pr-review` status `ready`，无 actionable findings；只读检查确认无未合并路径且暂存差异无空白错误。
- 验证：仓库不变量、45 项脚本测试、治理检查，以及 Leanback 64 项 / Mobile 42 项定向测试通过；Mobile 另有 1 项 TV-only 测试跳过。完整日志：`app/build/silent1566-sync/beta-pr-checks.log`。
- 未覆盖：原生视频回退 instrumentation 尚未在设备运行；真实 IME resize 和物理遥控器复测仍待 CI/设备。
- 下一步：创建本地合并提交，推送 `dev1`，创建中文 PR 到 `beta`，随后监听流水线并处理失败。
