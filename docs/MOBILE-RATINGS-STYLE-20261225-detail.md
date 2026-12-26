# 手机版详情页：小图标评分

## Recovery anchor

- 基线：`f7106bdf0ec256cda7592479fb7a486a564cec82`，`dev2`。5555《两京十五日》咕噜站源，深色 1080×1920，原图 `before.png`。
- 决策：按参考图把彩色平台标识与中性分值排在一行，去掉整块底色，只保留独立淡胶囊。最多默认六项，第七项才出现原位开合按钮。
- 不采用圆点加两行文字：首轮真机 `after-collapsed.png` 色点远离平台名，仍占两行。用本地矢量绘制和缩写，不引入远程图片或字体。保留原生量纲、顺序、平台名称的无障碍语义及窄屏简介规则。
- 边界：只改 `MobileRatingStrip`、`TmdbDetailActivity` 手机接线和 `MobileRatingStripTest`；不改数据源、Key、评分聚合、外链与电视布局。回退可撤销本任务提交。
- `MobileRatingStrip.setScore` 以 `ReplacementSpan` 绘制平台图形，数值 15sp，分母缩小；底层文字、无障碍说明保留平台名及原值，长按可查平台。`bind` 按内容量宽，整项换行，短行居中。
- `TmdbDetailActivity.overviewPreviewLines` 延续窄屏第 4 项起的紧凑简介，与第 7 项才显示的评分按钮分离。换源或换片恢复折叠，同条目重绑保留开合状态。

## 验收

证据目录：`/tmp/webhtv-mobile-ratings-style-20261225/`。`device-badges.log` 对应 Mobile arm64 Debug，5555 保留数据覆盖安装成功。实机为 Android 9、480 dpi、深色。

- 同剧同源：`before.png` → `tv-badges.png`。从仅显示 3 项的大色块变为 3+2 布局，5 项无开合按钮，`7.167/10` 保留，评分区高 192 px，播放底边 y=1535。`tv-tooltip.png` 确认长按显示 Trakt；节点检查确认可访问名称。
- 《指环王1：护戒使者》本次太奇站源返回 9 项，非先前追剧站源的 11 项。`lotr-badges-collapsed.png` → `lotr-badges-expanded.png` → `lotr-badges-refolded.png`：6→9→6，控件 y=1537–1681 不移动；默认及收起后播放底边 y=1873，展开增加一行，完整播放按钮随详情向下滚动可见。票房 $871.37M 单列，不计评分。
- API 28 Robolectric：按上一轮实测分值回放 11 项（`eleven-collapsed.png`、`eleven-expanded.png`），末行两项居中。另测 0–7 项边界、12 项、浅深色、256dp 窄屏 24sp、刷新和换条目。非 11 项真机复测，未实测电视画面或 TalkBack 语音。
- 回归：`icons-red.log` 暴露原两行版不满足横排与读屏约束；`height-red.log` 复现长分值首轮量宽不足，单项高 44 而非 28。按内容量宽后 `height-natural.log` 通过，296dp 下 5 项合计 64dp。`regression.log`：Mobile 70、Leanback 62 项定向测试全部通过，无跳过。

## 回退

由本任务的本地 annotated recovery tag 定位对应提交，在干净工作树上 `git revert <该提交>`，重建 Mobile arm64 Debug 后用 `adb install -r` 覆盖安装；无需清数据或迁移配置。
