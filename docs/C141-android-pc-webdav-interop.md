# C141：Android 与 PC WebDAV v2 互通

## Recovery anchor

- **状态**：设计已获用户确认，等待用户审阅本记录；实现尚未开始。
- **目标**：在不升级现有 PC 客户端的前提下，Android 通过同一 WebDAV 目录与 PC v2 共享可验证的观看历史/续播、可移植订阅地址和点播收藏。
- **基线**：Android `dev1@663c801d56e60258bab24cdf441d55645125f94c`；PC `dev1@35e6de6db9e4dd000b044ed11084c9f65e653deb`。Android 工作区已有 MPV 测试改动、`.scratch-goal/`、`ProxyChunkedResponsePolicy.java` 和对应测试，均为保护项。
- **下一步**：用户审阅本设计记录；批准后先以测试失败锁定 PC v2 fixture 和映射合同，再实现独立 bridge。

## 1. 已确认的用户决策

- PC 端本轮不升级；Android 适配当前 PC `webhtv-pc-sync` version 2。
- 首版共享：观看历史/续播、可移植订阅地址、点播收藏。
- PC 共享默认关闭；Android 原有 v3 同步继续保留。
- Android 加密 v3 模式不向 PC 明文文件写入；不把加密关闭作为隐式降级。
- 不使用 Android 的破坏性 `Backup.restore` 作为跨端导入器。

## 2. 事实与证据

| 事实 | 证据与影响 |
| --- | --- |
| PC 文件是 `webhtv-pc-sync-v1.json`，内部 `format=webhtv-pc-sync`，支持 version 1/2；version 2 才有 subscriptions/preferences。 | PC `apps/desktop-flutter/lib/core/webdav_sync.dart:13-14,396-510`，`apps/desktop-flutter/lib/services/webdav_transport.dart:152,234-239`。Android 必须严格写已知字段，不能把 v3 master 放进 PC 文件。 |
| PC 历史键由 `sourceDigest/siteKey/vodId/flag/episodeId` 组成，位置、时长、更新时间均为毫秒；播放地址只写 SHA-256 摘要。 | PC `apps/desktop-flutter/lib/core/webdav_sync.dart:232-258,580-662`。PC 不能凭摘要还原 Android 的原始 episode URL；Android 只能在本地有精确 URL 摘要或唯一可验证 TMDB 映射时应用。 |
| PC 来源摘要为 `SHA-256(UTF-8(trim(LocalSourceKey.of(url))))`；普通来源为 `local|<去空白、去尾斜杠的 origin>`，不额外小写化。 | PC `apps/desktop-flutter/lib/core/source_key.dart:35-74`，`webdav_sync.dart:232-235`。Android 必须逐字节复刻，不能使用 Android v3 的 UUID `syncIdentity` 替代。 |
| PC 订阅只接受安全 HTTP(S) URL、名称和更新时间；不传账号、敏感查询、私网/桥接地址；接收后不自动切换或下载。 | PC `webdav_sync.dart:59-139`，`services/webdav_sync_service.dart:105-137,315-342`。Android 只投影可移植点播来源。 |
| PC 收藏键为 `(kind, siteKey, targetId)`，没有 Android `cid`；PC 当前只承诺点播收藏的全局身份。 | PC `webdav_sync.dart:260-265,671-711`；Android `Keep` 的 `type=0/siteKey/vodId` 在 `Keep.java:27-147`。直播收藏不跨端猜测。 |
| PC 使用更新时间裁决、同时间稳定指纹和历史/收藏墓碑；订阅没有删除墓碑。整份 PC 文件用强 ETag/CAS 和 412 重读合并。 | PC `webdav_sync.dart:837-1047,1164-1202`，`services/webdav_transport.dart:434-531`。Android bridge 必须有独立 journal、未选类别原样保留和重复同步零写入。 |
| Android v3 已有模块适配、强 ETag、ZIP/inline、History 删除事件和完整身份保护，但其 master 只接受 `all/site/item` history scope。 | Android `WebDavEngine.java:430-458`、`WebDavJsonMaster.java:90-94`、`WebDavDataAdapter.java:293-354`。不能把 PC 文档当 v3 master，也不能把 PC season 删除扩大成 item/all。 |

外部依据：IETF RFC 4918（2007，访问 2026-12-12，规范等级 A）确认条件请求/ETag 用于避免未观察写入覆盖；CouchDB 官方冲突文档（访问 2026-12-12，等级 B）确认确定性 winner 不等于删除其他并发叶子。两者支持保留 PC 的 CAS、墓碑和确定性裁决，但不授权改变 PC 字段语义。

## 3. 方案比较与决定

### 3.1 不变更（否决）
Android 继续只写 `dottyback-plain-v3`/`dottyback-encrypted-v3`，PC 继续写自己的文件。风险最低，但无法实现用户要求的跨端历史、订阅和收藏共享。

### 3.2 两端升级共同新协议（否决）
可以加入稳定来源、原始分集身份和更完整删除范围，但需要发布 PC 改版，违反“现有 PC 不升级”；还会扩大桌面端回归、迁移和发布范围。

### 3.3 Android-only 双格式 bridge（采用）
Android 在同一 WebDAV endpoint 下独立读写 PC `webhtv-pc-sync-v1.json`，保留 v3 文件和 journal。PC bridge 使用独立 transport/document codec/journal/data adapter，不能复用 v3 的加密 master 或破坏性 Backup restore。

采用理由：满足已确认的兼容目标，回滚为关闭 bridge；不修改 PC，不覆盖 Android 既有数据；PC 无法表示的记录可以安全跳过而不是猜测或删除。代价是 Android→PC/PC→Android 的历史完整续播受 PC 摘要契约限制，订阅删除不传播，Android 私有模块不进入 PC 文件。

## 4. 推荐架构与数据流

### 4.1 文件与生命周期

1. 现有 `WebDavSyncManager` 读取设置后，先按现有路径执行 Android v3；若 `pcSharing` 开启且 `encrypted=false`，再执行独立 `WebDavPcSyncManager`。两个结果分开统计、分开诊断；一方失败不回滚另一方。
2. `WebDavPcTransport` 只访问 PC 默认文件名 `webhtv-pc-sync-v1.json` 及其随机临时对象；沿用不跟随重定向、强 ETag、`If-Match`、首次 `If-None-Match:*` + GET 校验 + `MOVE Overwrite:F`。
3. `WebDavPcJournal` 使用按 endpoint/账号/profile 隔离的本地文件，保存上次 PC 文档、history/favorite/subscription 指纹、已观察墓碑和映射状态。它不能读取或改写 `WebDavJournal`。
4. PC 文件缺失时创建 version 2 空文档；PC 文件格式、根字段、类别字段错误时拒绝本轮，不以空文档覆盖远端。

### 4.2 历史/续播映射

- 导出候选：Android `History` 必须能关联到唯一合法 `Config`；生成 PC `sourceDigest/siteKey/vodId/flag/episodeId`，`episodeId` 只写 `SHA-256(原 episodeUrl)` 或已是 64 位小写摘要的规范形式；`position/duration/create/update` 使用毫秒，不传原始 URL、cookie、请求头、token 或签名地址。
- 导入匹配优先级：同 `sourceDigest` 的唯一本地 Config → 同 `siteKey/vodId/flag` 的本地 History → episode URL 摘要精确相等；若无精确摘要，只有唯一且有明确 TMDB season/episode 证据时才允许映射。多个候选、来源不明、仅同名记录均跳过并保留远端。
- 应用导入记录时只更新本地已有可播放身份，保留 Android 本地 `cid`、原始 `episodeUrl`、播放内核、速度、画面比例等本地字段；不得把 PC 摘要伪装成播放地址。
- 导出/导入删除只处理 PC `historyTombstones` 能精确对应的历史身份；不把缺项、未选类别、部分捕获或 `season` scope 当成删除。

### 4.3 订阅地址映射

- 只处理 Android `Config` 中能证明为可移植点播 HTTP(S) 来源的 URL；按 PC 的安全 URL 检查拒绝内嵌凭据、敏感查询、私网、桥接来源和不可移植地址。
- Android→PC 写 `{url,name,updatedAt}`；PC→Android 创建未激活、无缓存的候选 Config，若相同规范来源已有条目则只更新名称/可移植元数据。
- 不自动切换当前源、不触发下载、不同步脚本/缓存/认证信息；PC 侧没有订阅墓碑，因此本地移除不传播删除。

### 4.4 点播收藏映射

- Android `Keep.type=0` 映射为 PC `kind=vod, siteKey, targetId=vodId`；只在 `(siteKey,vodId)` 与本地配置来源唯一时导入。
- `type=1` 直播收藏、缺站点/作品身份、多个 Android `cid` 竞争同一 PC key 的记录跳过；不把 `cid` 写入 PC 字段。
- 收藏使用 PC 更新时间/指纹和墓碑；Android 本地 journal 为没有独立更新时间的 Keep 记录保存捕获指纹，首次观察不产生删除。

### 4.5 UI 和安全边界

- 现有 WebDAV 对话框增加“PC 共享”总开关及历史、订阅、点播收藏三个子选项，默认关闭；取消勾选不是删除远端数据。
- `encrypted=true` 时 PC 共享控件禁用并说明 PC 文件不是端到端加密；不能自动切换明文或复制口令。
- 结果显示成功/跳过/未映射/冲突/删除计数和阶段错误，不显示原始 URL、凭据、签名地址或完整 PC 负载。

## 5. 实施边界

预计新增或修改的 Android 路径（实现阶段再冻结精确列表）：

- `app/src/main/java/com/fongmi/android/tv/webdav/WebDavPc*`：PC v2 codec、模型、transport、journal、engine 和 Android data adapter；
- `WebDavSyncManager.java`、`WebDavSettings.java`、`WebDavSyncDialog.java` 及中英文 WebDAV 文案：bridge 开关、选项和独立结果；
- `app/src/test/java/com/fongmi/android/tv/webdav/WebDavPc*Test.java` 与固定 PC v1/v2 fixture：协议、映射、CAS、删除和不泄露断言；
- 不修改 PC 仓库，不修改 Android v3 master/ZIP 协议，不修改已有 Android 加密语义，不改变其它 WebDAV 模块默认行为。

## 6. 测试与验收

### 6.1 JVM/fixture

1. 先写失败测试，证明 Android 当前不能读取 PC v2，再实现 codec 后转绿。
2. 用来自 PC HEAD 的固定 JSON fixture 验证：version 1/2、未知字段、凭据字段、URL 安全规则、sourceDigest/base64url 历史 key、毫秒字段、PC 收藏和订阅。
3. 反向 fixture 验证 Android 导出的 JSON 可被 PC 当前 Dart codec 解码；不修改 PC 源码。
4. 覆盖同时间稳定裁决、墓碑优先、412 重读合并、未选类别保留、空设备不产生删除、重复同步零写入和 journal 崩溃恢复。

### 6.2 真实跨端

- 使用隔离 WebDAV 服务和当前 PC `35e6de6db9e4dd000b044ed11084c9f65e653deb`，不使用用户现有文件或凭据。
- Android 模拟器 `192.168.50.3:5561` 用两个不同 package/UID：分别配置不同本地 Config ID，验证 Android→PC、PC→Android、两个端并发历史、可映射订阅、点播收藏、墓碑和重复同步。
- 断言 PC 旧客户端可打开 Android 写入的 version 2；未映射历史、直播收藏、不可移植订阅不会被删除或伪造。
- 记录 APK/PC commit、WebDAV 请求摘要、文档 SHA-256/ETag、应用回调和清理结果；测试结束卸载临时包、移除 reverse、关闭隔离服务。

### 6.3 不承诺

本阶段不承诺：只凭摘要直接从 PC 历史启动播放；Android/PC 的所有 `cid` 自动合并；直播收藏互通；订阅删除传播；season 删除跨格式往返；Android 加密 v3 与 PC 明文文件端到端兼容；真实第三方 WebDAV 服务的所有非标准行为。

## 7. 回滚与交付

- 代码回滚：使用任务提交的 `git revert`，不使用 broad reset；远端 PC 文件不删除。
- 行为回滚：关闭 PC 共享即可停止访问 `webhtv-pc-sync-v1.json`，Android v3 继续工作。
- 提交前 Lead 必须独立检查完整 diff、受保护脏路径、PC 文件兼容性和 5561 真实双向证据；完成后由 task guard 创建一个原子提交和 annotated recovery tag，不推送。

## 8. 设计确认记录

- 用户选择“现有 PC 不升级”。
- 用户选择“历史/续播 + 订阅地址 + 点播收藏”。
- 用户确认采用“Android-only PC v2 bridge，默认关闭 PC 共享，加密模式不写 PC 明文文件”。
- 设计记录完成后，等待用户审阅；在审阅确认前不实现代码。
