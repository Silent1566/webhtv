# 手机版详情页：多平台评分

## Recovery anchor

- 目标：`TmdbDetailActivity` 手机版让播放入口不再随平台数下移。按原有顺序取有值的前三项；不足四项不出按钮，超出时「全部评分 · N」就地展开，收起后只留前三。保留原量纲、外链与电视布局。
- 基线：`010101e02254afeadbad0607c3511a9832d634d2`，5555 / Android 9，1080×1920 浅色《两京十五日》：5 枚标签在海报右侧占 5 行，播放按钮被屏幕下沿裁切。
- 不改的代价：`activity_tmdb_detail.xml:325–362` 中 `ratingsContainer` 受海报右侧窄列限制。仅用原有 Flexbox 自动换行无法限制首屏高度；横滑又会把其余平台藏到屏幕外。
- 决策：沿用现有平台过滤、顺序与标签数据。在手机把评分移至 `heroRow` 后、`detailActions` 前，提供显式展开按钮；不在电视上挂载。票房是影片信息，不参与计数。
- 依据：[HIG Layout · Visual hierarchy](https://developer.apple.com/design/human-interface-guidelines/layout#Visual-hierarchy) “Use progressive disclosure to make layouts cleaner and easier to interact with.”；[HIG Disclosure controls · Best practices](https://developer.apple.com/design/human-interface-guidelines/disclosure-controls#Best-practices) “Use a disclosure control to hide details until they’re relevant.” 采用 Android 原生按钮和可缩放文字，不移植 iOS 控件。
- 实现：`TmdbDetailActivity.setupMobileRatings()` 将评分区移到简介后、操作前。`MobileRatingStrip` 按过滤后的视图计数；同一条目刷新保留展开，换源或换片重置。按钮使用简中、繁中和英文资源。
- 首轮《护戒使者》咕噜站源显示 9 项，长片名使播放按钮仍被裁切。窄屏有四项及以上评分时，`overviewPreviewLines()` 将简介预览从五行改为三行，仍可独立展开；平板和电视沿用原简介逻辑。

## 验收记录

本机临时证据：`/tmp/webhtv-mobile-ratings-20261225/`。5555 保留应用数据覆盖安装 Mobile arm64 Debug，Android 9 浅色，1080×1920。

- 《两京十五日》咕噜站源：`before.png` → `after-collapsed.png` / `after-expanded.png`。TMDB 7.167/10、豆瓣 6.5/10、IMDb 5.9/10；展开另见 Trakt 77%、MDBList 3.9/10。收放按钮始终在 y=1325–1469，播放按钮底边分别为 1661 / 1824 px，收起恢复前三项。
- 《指环王1：护戒使者》追剧站源：`lotr-final-collapsed.png` / `lotr-open-in-place.png` / `lotr-final-expanded.png`。默认 TMDB、豆瓣、Bangumi，展开后共 11 项，保留百分比与 /10、/100、/5、/4。票房 $871.37M 在元信息中，未计入 11 项。首屏播放按钮底边 1855 px，评分按钮展开前后均在 y=1519–1663。滚动核对全部值，收起后再开合简介，评分仍为前三项。平台数取决于本次返回的数据。
- `compact-build-tests.log`：手机包构建成功；手机 67、电视 62 项定向 JVM 测试通过，无失败或跳过。`MobileRatingStripTest` 覆盖 0–4 项、迟到更新、同条目刷新与切换、窄屏大字及 12 项满载。`twelve-collapsed.png` / `twelve-expanded.png` 是 Robolectric 离线样本，不是线上影片数据。
- 验证范围：未做电视真机、外链逐项跳转或全量构建矩阵。未修改数据源、评分聚合、密钥及外链逻辑；回退只需撤销本任务提交，无数据迁移。
