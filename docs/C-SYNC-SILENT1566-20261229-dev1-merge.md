# C-SYNC-SILENT1566-20261229 — 合并 Silent1566 到 dev1

## 合并决策（2026-12-29 CST）

- 用户指定 [webhtv/webhtv:Silent1566](https://github.com/webhtv/webhtv/tree/deee05f18e69fc21cf6b084b82f9b8907928aba2) 并要求合并最新改动；只更新本地。
- 第一父 `7245d3babfce47cfaca3887bc12a0cd89df4a845`；第二父 `deee05f18e69fc21cf6b084b82f9b8907928aba2`；共同祖先 `13605be1e18e631bfc884ee0564e2e034efc2dbe`。工作区初始干净，`git merge-tree` 预演有 17 个冲突路径。
- 不合并会遗漏全屏安全区以及换片、退出时的播放保护。直接采用上游树会回退本地 Room 51 / Beta 50、JAR 确认和主题控制。选择双父合并：保留 dev1 已适配的实现，补齐差异并保留上游 Room 历史记录。
- 无依赖、锁、补丁、制品/ABI 变更。不重复移植已覆盖的 Exo、MPV 和公共播放补丁，不引入新策略。
- 一手证据：下表冻结源提交和本地对应补丁；重点核对 `SiteViewModel.detailContent` 的刷新参数、`PlayerManager` 的启动计时与手动切换、Room 发布前检查及 WebHome 对原生安全区与网页自适应的区分。

## Silent1566 提交台账

| 提交 | 父提交 | 语义 | 归类 / dev1 证据 |
| --- | --- | --- | --- |
| [`5fef516f04bc80588c8a55a54ca3fdb21639ea56`](https://github.com/webhtv/webhtv/commit/5fef516f04bc80588c8a55a54ca3fdb21639ea56) | `13605be1e18e631bfc884ee0564e2e034efc2dbe` | 空直播占位过滤 | covered · `3e77f95a95f1edd894cdb1eaebd2bd8d09ceeea5` |
| [`bf29551923daf6b68bd189888236e9f57ebd431b`](https://github.com/webhtv/webhtv/commit/bf29551923daf6b68bd189888236e9f57ebd431b) | `5fef516f04bc80588c8a55a54ca3fdb21639ea56` | 删除或同名替换本地 JAR 后丢弃旧缓存 | covered · `d9d7459258c6910afeb86c4bcac53ba5f2a80536` |
| [`67414989c0da9c0bc0bc833458f381152aed08cc`](https://github.com/webhtv/webhtv/commit/67414989c0da9c0bc0bc833458f381152aed08cc) | `bf29551923daf6b68bd189888236e9f57ebd431b` | DV5 输出与回退保护 | covered · `898ec938418ae5401ab2ccb67e4c2ce9dfa06697` |
| [`6ef0db0ee823f683e88c36e17d37968ea14faefe`](https://github.com/webhtv/webhtv/commit/6ef0db0ee823f683e88c36e17d37968ea14faefe) | `67414989c0da9c0bc0bc833458f381152aed08cc` | MPV DV5 慢时钟保护与丢帧提示 | covered · `3c14392a99af5e2f9b4897a60cde0b49959b856a` |
| [`91db3a0dfc87a8bca9738d8b815ac17fb5f32705`](https://github.com/webhtv/webhtv/commit/91db3a0dfc87a8bca9738d8b815ac17fb5f32705) | `6ef0db0ee823f683e88c36e17d37968ea14faefe` | 点播恢复候选与旧请求隔离 | adapted · 换片先清理旧会话，其余沿用 `5f70621fe570082e77a08ce48aa8a2fd4991402a` |
| [`2f797fcc58719c8b55554bf177333328ea98bb7a`](https://github.com/webhtv/webhtv/commit/2f797fcc58719c8b55554bf177333328ea98bb7a) | `91db3a0dfc87a8bca9738d8b815ac17fb5f32705` | 手动切换内核限次刷新 | adapted · 补退出检查，其余沿用 `cd9e72c52c20fabe7a35ce084f83c7584196529b` |
| [`98447fd7dd13cc9c1d263107bdc826fd865a1432`](https://github.com/webhtv/webhtv/commit/98447fd7dd13cc9c1d263107bdc826fd865a1432) | `2f797fcc58719c8b55554bf177333328ea98bb7a` | 普通字幕透明底 | covered · `0cd520991fd2c4a7fc92b111df42e58a60b81912` |
| [`7a82719ad5ed59211c31b99f94249954ecd576d5`](https://github.com/webhtv/webhtv/commit/7a82719ad5ed59211c31b99f94249954ecd576d5) | `98447fd7dd13cc9c1d263107bdc826fd865a1432` | 网络点播 60 秒起播窗口 | covered · `3fba85fae06f28f3859d0ae9c4cdf1450c876cdc` |
| [`a04f165f1c424585301aa71eb1bed7eb511f9935`](https://github.com/webhtv/webhtv/commit/a04f165f1c424585301aa71eb1bed7eb511f9935) | `7a82719ad5ed59211c31b99f94249954ecd576d5` | 版本升级及发布的 Room 门禁 | covered · `5711e16dd3d224c0e931bc626066d87655b812c2` |
| [`deee05f18e69fc21cf6b084b82f9b8907928aba2`](https://github.com/webhtv/webhtv/commit/deee05f18e69fc21cf6b084b82f9b8907928aba2) | `a04f165f1c424585301aa71eb1bed7eb511f9935` | 手机 WebHome 全屏安全区 | merged · 合入六文件补丁，保留本地主题判断 |

## 检查点 2026-12-29：冲突处理与验收

- 相对第一父共 13 个路径：WebHome 六个文件、双端 `VideoActivity` 与两份选集测试、三份文档。17 个冲突路径均已处理；WebHome 增删行与上游补丁顺序一致，保留本地主题判断。
- 手机、电视 `onNewIntent` 在保存历史后、替换 extras 前只重置并停止自己持有的旧会话一次。`isCurrentPlayerContentRequest` 增加退出检查；沿用请求代次、详情刷新语义、候选恢复和手动切核回退，不重复引入计时器。
- 保留现有 JAR 确认、空直播过滤、DV5、字幕与 60 秒起播逻辑。Room 沿用 50→51 迁移和单一版本来源；上游 37/38 仅作历史记录。

## 验收与回滚

- 两份选集测试经授权同步实际 `onRefresh` 重载，新增四项回归先失败后通过；独立 JUnit 17/17。ARM64 定向回归手机 185/185，电视 134/135。
- 唯一失败：`VideoDanmakuOwnershipTest.newerPlaybackFinishesBeforeCanceledOldHttpAndOnlyNewResultApplies` 等待第二集模拟请求超时。第一父独立快照和合并后单跑均在第 278 行失败。用户选择按原范围合并，未修改该测试或弹幕实现。
- 另跑手机 `WebHomeChromeControllerTest` 6/6。相同 390×720 暗色离线 Robolectric 布局示意：状态栏高度 42 px，容器顶部从 0 变为 42 px。未做真机验证。
- `test_agent_verification.py` 45/45，Room 发布脚本测试 4/4，`check_release_room_schema.py` 返回 `database_version=51`。未验证线上发布标签。
- 仓库不变量按暂存树的 LF 字节核验。Windows 工作区启用 `core.autocrlf=true`，导致 29 项原始字节校验差异；与 Git 文件逐项对照，29 项均符合锁文件，未改动制品或锁。
- 回滚：`git revert -m 1 <合并提交>`，不重写历史。用 `git tag -l "recovery/C-SYNC-SILENT1566-20261229/*"` 定位本次注解恢复点。

## Recovery anchor

- 目标、双父和核验结果见上；仅本地合并，不推送。下一步：如需排查已复现的弹幕超时，单独跟进该用例。
