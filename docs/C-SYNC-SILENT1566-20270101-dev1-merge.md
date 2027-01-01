# C-SYNC-SILENT1566-20270101 · 将 Silent1566 最新两项修复合入 dev1

## 决策与来源（2027-01-01，上海时间）

- 用户指定合并 `webhtv/webhtv:Silent1566` 最新改动；本地双父合并，不发布。第一父 `c01e51d041054b2bc028420400ee6a3ddcfd6c20`，第二父 `7e4eb0026d1f1b08ccd19367a005a76c3fb09050`，共同祖先 `01868851b506e95181ddb388734a79fa0e4253c7`。初始工作区干净。
- 不合并：直播已覆盖，但电视 READY 和两端未再收到 READY 的恢复路径可能残留超时提示。原样替换：会丢失本地的拖动进度保护、断点续播与首帧统计；上游共享测试也不识别手机的错误容器。
- 采用：沿用 dev1 的回调与布局，仅补缺少的 `hideError()`，共享回归按产品读取实际错误文本。局限于应用界面和测试，不变更媒体依赖、ABI、性能策略或播放内核。无新的协议或算法取舍，不需要外部基准。

## 上游提交台账（一级证据：冻结提交、对应源码及测试）

| 上游提交 | 父提交 | 处置与依据 |
| --- | --- | --- |
| [c40efaf9f909c6c88bebf8c27e8c777e74ebf45d](https://github.com/webhtv/webhtv/commit/c40efaf9f909c6c88bebf8c27e8c777e74ebf45d) | `01868851b506e95181ddb388734a79fa0e4253c7` | covered：本地 `fafdbfb9c62aa800dfcf4197dd0248c56a0285cd` 已有 `LiveActivity.selectChannel`、节目单数据重绑和延迟单击清理，保留 `onStop` 的倍速和画中画清理、设备测试销毁等待 15 秒和复测记录。 |
| [7e4eb0026d1f1b08ccd19367a005a76c3fb09050](https://github.com/webhtv/webhtv/commit/7e4eb0026d1f1b08ccd19367a005a76c3fb09050) | `c40efaf9f909c6c88bebf8c27e8c777e74ebf45d` | adapted：`VideoActivity.onStateChanged` 手机已清错，电视在请求有效性判断后补齐；`onPlayingChanged(true)` 双端清错。保留 `canHideSeekProgress()` 和 `applyPendingResumeSeek()`。`view_widget_vod` 手机使用 `errorText`，电视使用 `text`。 |

## 验收与回滚

- 直播三文件相对第一父零差异。两端 `VideoErrorRecoveryTest`：直接 READY 与只收到播放恢复均清空并隐藏错误；IDLE、未播放不得抹去真实错误。检查生命周期、仓库不变量、验证脚本、上游索引和暂存差异。
- 回滚整组用 `git revert -m 1 <合并提交>`，按 `recovery/C-SYNC-SILENT1566-20270101/*` 查本地注解标签。

## 验证结果

- 5 个冲突文件均已处理；直播实现、设备用例和既有记录逐字节保留第一父版本。双端生产代码仅新增三处清错，不重新记录首帧，不提前收起拖动加载提示。
- ARM64 Debug 两端共 24/24 项点播恢复及生命周期测试通过；拖动状态机和双端 READY 保护 9/9 通过。初次离线缺少 AndroidX Test Monitor 1.8.0，使用项目配置的仓库补齐后执行。设备补验见下。
- 额外的电视 `VideoActivitySeekProgressSourceTest` 2/3。`historyKernelRebuildRebindsSeekView` 第 29 行仍要求在 `applyHistoryPlayerKernel` 直接调用 `preparePlayer`；第一父自 `cd9e72c52c20fabe7a35ce084f83c7584196529b` 已转调 `preparePlaybackKernel`。对照第一父确认断言检查的源码不变、直接调用查找返回 -1，实际进度条重绑仍在辅助方法中。该既有失败未修改，Gradle 合计 35/36，未跳过。
- 仓库不变量、自动验证器 45/45、上游检查点、工作树差异检查通过。检查日志位于 `build/C-SYNC-SILENT1566-20270101/`。

## 5561 设备验收与 beta 同步（2027-01-01）

- `eba9fc063962fb4414a80578c06301d967c2e42d`，Android 9 / API 28，手机和电视 ARM64 Debug 隔离包。设备安装包与本次构建 SHA-256 一致；3 个设备用例均通过，未跳过。
- 手机直播：全屏单击当前频道打开节目单、返回、无节目收起、多线路双击换线、未来节目不回看、已播节目回看请求起止秒数均通过。使用设备本地 HTTP 服务，不代表外部直播源可用。
- 点播：本地 H.264/AAC 样本真实播放后注入超时提示，IDLE 和未播放保留提示，READY 清空且不提前关闭拖动保护。真实暂停再播放，两端均未收到新 READY，仍清除错误层及文案；手机 685 → 1431 ms，电视 651 → 1392 ms，拖动至 15 秒后均继续播放且无加载圈。未模拟公网实际超时。
- `dev1` 合入 [beta PR #719](https://github.com/Silent1566/webhtv/pull/719) 的合并点 `c8f0cfac1f6f1ffb8b9b1cdf9b6bc4b28aca3782`。合入前后代码树一致，仅补记验收；直播功能此前已由 [PR #717](https://github.com/Silent1566/webhtv/pull/717) 进入 beta。

## Recovery anchor

- 双父及处置见上，以本次本地注解标签定位合并点。若继续，独立跟进电视历史内核重建的源码断言。
