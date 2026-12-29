# C-SYNC-SILENT1566-20261223 — 将 Silent1566 合入 dev2

## 合并决策（2026-12-23 CST）

用户指定 [webhtv/webhtv:Silent1566](https://github.com/webhtv/webhtv/tree/8cce198ad439b72023508eeb2fbf1dfc8533dd15) 并要求合并最新改动。第一父 dev2 为 `61b1160613c041c2b296232925f0058e2cfb65d2`，上游从共同祖先 `ebfab1bf8292af494e600909e6a79a6f337d4269` 快进至 `8cce198ad439b72023508eeb2fbf1dfc8533dd15`，新增 16 个提交、82 个路径。初始工作区干净；仅本地合并，保留历史，不推送。

- **不合并**：保留现状，但缺少 #164 的启动缓存和代际保护、#162 的列表与请求互斥、特效弹幕及最新触控修复。
- **直接采用上游文件**：预演有 27 个冲突文件，覆盖会丢失 WebHome 注入、异步清理、换源与预载、焦点等下游逻辑。
- **采用双亲合并并逐块适配**：取上游最终状态而非逐项摘取中间版本。兼容两侧既有接口，不引入新策略。Media3 弹幕的补丁、构建脚本、锁、Maven 制品和双端调用一起合入；不替换 nextlib/MPV 或更改 ABI。

### 一手证据（同日读取，A 级：固定版本源代码、测试与构建输入）

- [启动配置和插件缓存](https://github.com/webhtv/webhtv/pull/164)：上游 `VodConfig.load`、`JarLoader.load`、`VodConfigStartupCacheTest`、`JarLoaderCacheTest`。保留 dev2 的 `BaseLoader.awaitClear` 和 `SiteApi` 的预载版本检查；摘要用于缓存完整性，不当作来源认证。
- [列表和播放竞态](https://github.com/webhtv/webhtv/pull/162)：上游 `RecyclerSafe`、`SiteViewModelPlayerSwitchTest`、`SearchSuggestInvalidationTest` 与后续 `VideoPlaybackDetailsTest`。需兼容 dev2 的选集、临时倍速和 `NextEpisodePreload`。
- [原生特效弹幕](C-DANMAKU-RICH-STYLES-IMPL-native.md)及[焦点跟进](C-DANMAKU-RICH-STYLES-TV-FIX-native.md)：`DanmakuSettingPanel`、`DanmakuRichStyleTest` 与 `scripts/build_media_deps.sh:apply_media_patches`。保留图层优化和 dev2 的 `nextlib-av3a-diag.patch`。无新外部协议、算法选型或性能结论，外部规范、同类项目和论文不作为本次分支合并依据。

### 验收与回滚

冲突标记、未合并索引项均为零；制品与补丁匹配上游和本地锁；双端 ARM64 Debug 定向单测覆盖冲突路径；仓库不变量、验证脚本测试和上游检查点通过。核对双亲、注解恢复标签和干净工作区。回滚用 `git revert -m 1 <合并提交>`，不要单独替换制品或重写历史。

### Silent1566 提交清单

| 提交 | 父提交 | 变更 | 归类 |
| --- | --- | --- | --- |
| `1c459371521ff7e771bf527377aa5264c074fcfc` | `66f9951496bad74a1133552f0d0f1c2ec859fb2c` | docs(danmaku): define rich comment styles, motion tiers and independent frame ratio | maintenance-only |
| `a5ff36eefdd121f5695ee0c682cf2150ac6a7c54` | `1c459371521ff7e771bf527377aa5264c074fcfc` | feat(danmaku): add native rich comment styles, motion tiers and frame ratio | candidate（随分支合入） |
| `76f26d26a78426dceb35a4e34c4eec14801efe64` | `0eedf2f806dd569c95c82269945bb8ce30a5d495` | perf(startup): add MD5/CRC-verified JAR cache, schema-validated config generation, and exit lifecycle guards | candidate（随分支合入） |
| `945627effac2010d0c61adcc551bc0aa5635e918` | `76f26d26a78426dceb35a4e34c4eec14801efe64` | fix(startup): serialize active config writes, join initial loads and isolate refreshed spiders (#164) | candidate（随分支合入） |
| `4d3a849a0c402428b0af802b70eb6f231ee7b715` | `0eedf2f806dd569c95c82269945bb8ce30a5d495`<br>`945627effac2010d0c61adcc551bc0aa5635e918` | Merge PR #164 by @yyyyy114514: startup configuration and verified JAR caching | covered（合并节点） |
| `9b7fc656e967e5224cb76cf7fceae79854bf1e82` | `0eedf2f806dd569c95c82269945bb8ce30a5d495` | fix(leanback): prevent RecyclerView layout crashes, close player/suggest race windows, fix speed boost | candidate（随分支合入） |
| `148724feb2c5bbbc4b1e200f168ccff9acb39910` | `4d3a849a0c402428b0af802b70eb6f231ee7b715`<br>`9b7fc656e967e5224cb76cf7fceae79854bf1e82` | Merge PR #162 by @yyyyy114514: RecyclerSafe, player/suggest race guards and speed boost | covered（合并节点） |
| `6dfb28b8127631207a780a574b85b53dcc4f1981` | `148724feb2c5bbbc4b1e200f168ccff9acb39910` | fix(leanback): serialize Source ownership, prevent RecyclerSafe drops and harden PR #162 fixes (#162) | candidate（随分支合入） |
| `891ce6697009c0d3ce478b4216d8e19fe603945c` | `a5ff36eefdd121f5695ee0c682cf2150ac6a7c54`<br>`6dfb28b8127631207a780a574b85b53dcc4f1981` | Merge branch 'main' into wt/silent1566-dev1 | covered（合并节点） |
| `a1aed54c41ece1e275dd22c89bf6c27ddad1845b` | `a5ff36eefdd121f5695ee0c682cf2150ac6a7c54` | fix(danmaku): improve TV focus and sweep visibility | candidate（随分支合入） |
| `d941a64502cdef850383a6d1ce93f424b91cd386` | `a1aed54c41ece1e275dd22c89bf6c27ddad1845b` | fix(leanback): focus a visible VOD action when the default is hidden | candidate（随分支合入） |
| `ee660e05654889e677954c20cda2673302ed209a` | `d941a64502cdef850383a6d1ce93f424b91cd386` | fix(leanback): stop pulling visible VOD actions left on every focus change | candidate（随分支合入） |
| `cf62858eecb83528712ad07d59eb8cfc997b8765` | `891ce6697009c0d3ce478b4216d8e19fe603945c`<br>`ee660e05654889e677954c20cda2673302ed209a` | 合并本地 Silent1566 分支最新修复并保留 main 合并与 5555 模拟器验证改动 | covered（合并节点） |
| `7058d46437c59e90998c3b90be70e63d05a4f642` | `cf62858eecb83528712ad07d59eb8cfc997b8765`<br>`ebfab1bf8292af494e600909e6a79a6f337d4269` | 合并 Silent1566 远端弹幕图层优化，保留特效样式与电视端焦点修复 | covered（合并节点） |
| `94b2a69e0d535268f12816c1fc72addb2d8f0bb4` | `ee660e05654889e677954c20cda2673302ed209a` | fix(leanback): keep video touches from stealing VOD control focus | candidate（随分支合入） |
| `8cce198ad439b72023508eeb2fbf1dfc8533dd15` | `7058d46437c59e90998c3b90be70e63d05a4f642`<br>`94b2a69e0d535268f12816c1fc72addb2d8f0bb4` | 合并 Silent1566 电视端触摸修复，避免滑动视频时抢走播放控制栏焦点 | covered（合并节点） |

## 合并结果与验证（2026-12-23 CST）

27 个冲突已逐块解决，保留两侧历史。配置和双端播放分别做了独立审查。

- `BaseConfig` / `VodConfig`：保留代际校验、启动缓存、私有加载、订阅凭据剥离、WebHome 与自定义规则。审查发现空站点加非空 flags 仍可通过结构校验、异步失败时事件早于备用地址判定。两处均先用 `VodConfigAndHomeLifecycleTest` 复现，再改为自定义站点注入后校验非空、失败分派后校验当前代次再发事件，避免覆盖好缓存或重复刷新。
- 加载器保留异步清理、命名空间、WASM 和 Python 预加载，合入 JAR 校验及 SpiderCache。`DownloadAtomicTest` 直接使用本地回环下载构造器，生产工厂保留 GitHub 代理策略。
- `SiteViewModel` 的三参详情调用仍表示刷新；双端 `VideoActivity` 单独控制是否停止旧播放并校验请求代次。电视首页、搜索、列表合入生命周期保护和 RecyclerSafe。焦点测试按 dev2 实际可见按钮、全屏和可滚动尺寸验证右键与滑动，不绕过按键分发。
- 弹幕补丁与 `media3-ui-danmaku` 仓库文件同第二父；补丁、AAR、源码包的 SHA-256 匹配锁，16 份伴随校验通过。`nextlib-av3a-diag.patch` 与第一父一致，仍在构建脚本与锁的路径清单中。

### 验收证据

- ARM64 Debug 双端生产和单测 Java 编译通过。最终定向测试：电视 35 套件，310/310 通过；手机 30 套件，502 项中 489 通过、1 项仅限电视的焦点测试跳过、12 项失败。
- 手机端 Gradle 任务非零。第一父导出树对照 6 套件 255 项，同样失败 12 项：`VideoActivityLayoutTest` 10 项、`TvAppExitSourceTest` 和 `TmdbUIAdapterTest` 各 1 项。逐项核对 JUnit XML 的用例名、异常类型、消息和断言行号完全一致，未改这些既有失败。
- `check_repo_invariants.py` 通过，`test_agent_verification.py` 45/45。上游检查点未全绿：第一父评估索引第 559 行已指向缺失的 `C-TV-DANMAKU-CONTENT-UI.md`；弹幕制品、锁和补丁的变更属于本次范围。
- 日志目录：`/var/tmp/webhtv-dev2-sync.9NVeHM6c`，见 `review-config-{red,green}.log`、`accepted-{tv,mobile,invariants,guard,checkpoint}.log`、`baseline-mobile.log`。未做真机回归或全 ABI 重建。

## Recovery anchor

目标、双亲与验收见上。无待合入的代码修正；遗留项限于上述基线失败及未做的设备验证。仅本地归档，不推送。用 `git tag -l 'recovery/C-SYNC-SILENT1566-20261223/*'` 定位本次注解标签，其指向的双亲合并即恢复点；如需撤销，执行上面的第一父回滚方案。
