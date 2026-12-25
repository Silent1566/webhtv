# 手机版详情：所有有效评分直接显示

## Recovery anchor

- 基线：`11a502d45672e391d5260f4350760df9a1cc2ca9`，已合入当时的 `origin/beta`。
- 以用户最新决定替代之前的六项预览和半透明胶囊：评分整区和单项均无底色，不折叠，按已启用的平台与原顺序展示，不改变平台标识、单位、外链及简介开合。
- 范围：`MobileRatingStrip`、`TmdbDetailActivity` 手机接线、三份评分文案、`MobileRatingStripTest`。
- `MobileRatingStrip.bind` 只显示已筛选的评分，整项居中换行，去掉单项背景和预览状态。`TmdbDetailActivity` 不再传评分展开键；窄屏简介仍按原规则展示。

## 验收与回退

- Android 9 设备 5555 保留数据覆盖安装 Mobile arm64 Debug。《指环王：力量之戒》第三季浅色详情 1080×1920：旧版展开和新版默认均为同一组 7 个分值。新版按 3+3+1 直接显示，评分区高从 432 px 变为 252 px，播放按钮完整可见。长简介展开后正文延伸至屏幕外，点击正文收起后 7 项仍全显。
- 证据目录：`/tmp/webhtv-mobile-ratings-flat-20261225/`，`before.png` 与 `after.png` 为真机图，轮播背景和滚动位置有差异。`eleven-dark.png`、`twelve-light.png` 与 `twelve-dark.png` 为 Robolectric 样图，非真机数据。
- 组件测试先在旧实现复现 7 项失败，改动后全部通过；覆盖延迟到达、筛选、空态、窄屏大字、主题切换及名称可访问性。`flat-build-regression.log`：Mobile 70、Leanback 62 项定向测试通过，均无跳过。`repo-final.log`：仓库约束和 45 项验证测试通过。
- 回退：在干净工作树上对本任务恢复标签指向的提交执行 `git revert`，重建手机包后保留数据覆盖安装。
