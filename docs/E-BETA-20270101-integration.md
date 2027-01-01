# E-BETA-20270101 · 同步 beta 并提交播放器依赖与切核修复

## Recovery anchor

- `dev1` 的合并起点为 `f7f970c2b3e11b64f58bc3b1f4b41b415ef747d8`，目标 `Silent1566/webhtv:beta` 为 `f8da59cf76da1fe394a31009b35910aa51fd1155`。远端 `dev1` 的 `6f53db013e7871918c25f30fcb551e328b8afdd6` 已包含在该 beta 中。
- 本次范围为同步最新 beta、推送开发分支和提交 PR，跟进 PR 触发的检查。保留 [nextlib 的使用限制](../third_party/nextlib-media3ext-compat/rc02/README.md)，HPM 与 AV3A 的发布限制仍然有效。
- 本次合并保留两侧历史，冲突时按各自范围核对。需要回退时按第一父定位合并前的开发分支，已共享的历史使用独立回退提交。

## Checkpoint 1 · 2027-01-01

- beta 中 [#715](https://github.com/Silent1566/webhtv/pull/715) 与 [#717](https://github.com/Silent1566/webhtv/pull/717) 的豆瓣搜索和直播节目单相关变更共 11 个文件，与开发侧变更无交集。合并后这些文件与第二父字节一致，其余已跟踪文件与第一父一致。
- 保留 [Media3 和 nextlib 配套升级](E-DEVRC-20270101-local.md) 与 [转译窗口修复](E-DEVVID-20270101-local.md)，来源包括 [AndroidX Media](https://github.com/androidx/media/commit/73b646cf545b31a92bfd90ec697906f319fe5410)、[nextlib #258](https://github.com/anilbeesetti/nextlib/pull/258) 对应的 `d274bea48e3e5f62bde778397084e03d4de1891d` 和 [FongMi/FFmpeg](https://github.com/FongMi/FFmpeg/commit/6ce72d7d1b3fc03850fb07df8ac6443e92825e56)。
- 合并树通过 `git diff --check`、仓库不变量、45 项自动验证测试、2 项 dev1 RC02 适配测试、9 项窗口回归以及 5 项稳定制品测试。设备和四变体实测见[此前的验收记录](E-VID-20270101-video.md)。下一步为核对 PR 所在提交的远端检查结果。
