# E-FULL-20261230：预发布版 Media3 与 nextlib 配套升级

## Checkpoint 1：2027-01-01 13:56 CST，按用户最新要求先本地合入已完成的 Exo 依赖单元

### Recovery anchor
- 本节取代 2026-12-31 暂停说明的当前状态。用户已限定本地开发验证，2027-01-01 要求把已完成部分先合并。只收上游 Exo：Media3 `1.12.0-rc02-fongmi` 基于 `73b646cf545b31a92bfd90ec697906f319fe5410`，nextlib `1.12.0-rc02-0.21.0-fongmi-softload-av3a-avs3-ffmpeg91-r1` 基于 `d274bea48e3e5f62bde778397084e03d4de1891d`，其 FFmpeg `6ce72d7d1b3fc03850fb07df8ac6443e92825e56`。未升级 MPV，未解除 HPM/AV3A RELEASE-HOLD，不推送、PR、发布或远程 CI。
- 既有评审见下方。保持旧版不能使用新 API；未适配 RC02 曾出现 8 处编译错误。保留 [TrackSelector](https://github.com/androidx/media/blob/73b646cf545b31a92bfd90ec697906f319fe5410/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/trackselection/TrackSelector.java) 新回调与 [Flags](https://github.com/androidx/media/blob/73b646cf545b31a92bfd90ec697906f319fe5410/libraries/common/src/main/java/androidx/media3/common/Flags.java) 对应版本语义；通过 [调度增量](../third_party/patches/media3-rc02-scheduling.patch) 保留单实例覆盖，不全局强制。Exo 五处接口适配、依赖目录、[锁](../third_party/media-lock.json)、[本地配方和使用限制](../third_party/nextlib-media3ext-compat/rc02/README.md) 一起交付。
- 上游与已验收隔离树 `build/player-full-20261230/exo-app` 核对 473 个变更文件，仅 `scripts/test_verify_exo_ass.py` 有差异：隔离树测试夹具只复制第一份补丁，曾出现 7 条 FileNotFoundError；改按锁完整复制，19/19 通过。稳定性检查 5/5、治理测试 34/34、仓库不变量、脚本语法、三份补丁摘要通过。运行时文件未二次修改。
- 既有 `review/exo-gradle-3.log`、`review/packed-exo.log`、`review/exo-{mobile64,mobile32,tv64,tv32}.log` 为上游四变体验收；本次再以上游树 `verify_avs3_contract.py` 和 `verify_exo_ass.py` 逐一复核四份原 APK，均匹配；本次未上机。联合 MPV 的切核、图形、AAC、预载候选一律不带入。
- 回滚：以本地 `recovery/E-FULL-20261230/` 注释标签定位本次提交，整体 revert 回到 `01868851b506e95181ddb388734a79fa0e4253c7` 的依赖单元，不拆换单一 AAR。单一下一步：dev1 `a310603ea764db6cfbf2970a41145138e82b86ea` 独立评估保留弹幕特效及音频诊断的精确上游合入，不以此处结论代替 dev1 验收。

## Recovery anchor（历史）
- 2026-12-30 CST，用户明确要求全面升级、上游先行，原为开发/测试版本的组件按原渠道跟进最新可配套版本。上游 `webhtv/webhtv:Silent1566@01868851b506e95181ddb388734a79fa0e4253c7`；`Silent1566/webhtv:dev1@a310603ea764db6cfbf2970a41145138e82b86ea`。两仓干净，先 Exo 再 MPV 再共同验收。
- 2026-12-30 22:55 CST，旧基线 23 项重放完毕，旧发布源码比对：Exo 364、common 162、ui-danmaku 24 文件一致，extractor 358 一致，BoxParser.java 的 ALAC 差异由封装组依已发源包修正。RC02 隔离目录 `build/player-full-20261230/media/`，`src` 的未提交索引作为官方基线，不能用 HEAD 或整棵稀疏树作补丁；`merge.py` 会重写源码，不可重新运行。
- 首轮 57 个标记路径、另 3 add/add。核心和编解码已解决冲突：保留 RC02 擦除 seek 等待与按轨预热、集中在 replaceStreamOrDisableRenderer 判定原视频尾帧进度失效，补齐截断队列时取消；字幕用字幕时基求 cue，回到渲染时基唤醒，保留时间哨兵。10 个核心 Java 语法解析和差异检查通过，`media-codec-evidence/VideoProbe.java` 复验 16 个 AV1 与 7 个 HEVC JDK 夹具；都不代替 Android 编译、播放与退出测试。
- 2026-12-31 01:08 CST，隔离 `media/joint` 同步流媒体组定稿；`build-prep/publish5.log` 离线 17 个模块、485 个任务成功。`joint/media3-rc02-webhtv.patch`（SHA-256 `616cdce4598db120a20c59f1048f2e3fd60dde4cea10a311c4a7a08bef3f9137`）312 处文件差异，`replay-rc` 从官方索引重放，4,409 个路径的内容、执行位、软链接逐项一致。未验证：完整测试、App 联编、双 ABI 实机与发布。
- 范围待确认：[HPM 许可](../third_party/avs3-hpm/LICENSE.HPM) 第 12–20 行限定用途；FFmpeg `6ce72d7d1b3fc03850fb07df8ac6443e92825e56` 的 `dependency/avs3a/include/avs3_dec_lib.h:2–6` 指向 [UWA 共享政策](https://www.theuwa.com/UWA_Code_Sharing_Policy_en.pdf)（第 6 条对获授权会员提供目标码有条件限制）。两个组件沿用旧依赖，不将旧产物、开源仓库或编译通过视为公开分发许可。待用户明确，暂不替换运行时、继续关联原生构建或推送。
- 2026-12-31 03:32 CST，`Silent1566` 仍在上述起点，守卫 `E-FULL-20261230` 进行中；无提交、标签、合并和推送。已将 RC02 源码补丁、六个历史增量脚本的版本保护和 `ExoDiagnosticCollector` 跟随 `BuildConfig.MEDIA3_VERSION` 的改动放入上游工作树。App 当前坐标、锁、Maven、nextlib 及 MPV 运行库未换，故配套升级测试仍未满足；不要以旧包实测替代新包。
- 单一下一步：确认 HPM 和 AV3A 的使用范围。未确认期间保留 `build/player-full-20261230/mpv/lower/RELEASE-HOLD`，不处理含两组件的原生构建、链接、App 打包、运行或发布。若仅允许本地，先验证 nextlib 新配方，再以配套版本联动安装、验收；公开 GitHub/PR/CI 须另有覆盖依据。

### RC02 独立验收（2026-12-31 CST）
- 下文暂存路径相对 `build/player-full-20261230/`。最终 [Media3 源补丁](../third_party/patches/media3-rc02-webhtv.patch) SHA-256 `a1e9ccb14de5fc8d62a903506cc478386e6a99bb5313ddb7e653777e57dfe844`，315 文件，+28446/−851，取代早期快照。官方 `1.12.0-rc02` 解引用 `73b646cf545b31a92bfd90ec697906f319fe5410`；纯 RC02 稀疏索引按锁重放后树 `cc4f05ea6e9249c04838c3f11080ec3240c6f28e`，4,409 路径的文件模式、链接与内容均同 `media/joint/src`。
- `media/joint/build-prep/accepted` 汇总定向用例 31 套 656 例，失败、错误、跳过均为 0。`unit4.log` 复现字幕延迟 500 ms 错加到流尾预读；修正字幕与渲染时基转换，负偏移不重复提前预读。`unit8.log` 暴露 HLS 模拟调用仍七参，校准为八参，恢复官方同提交的 MP4 测试资产并修正参数化过滤，`unit9.log` 通过。后续仅变更打包用的 CMake 调试路径映射和发布 AIDL 生成注释。
- `recipe-publish.log` 首次异路径构建被锁拦下：JNI 的调试目录影响 Build ID，AIDL 注释泄露本机路径；均从生产源头规范。增量编译还造成单个 Session 匿名类仅本地变量名变化，故以干净构建为准。`clean-publish.log`、`verify-publish.log` 各 485 项全部执行并成功，17 个版本目录共 340 份文件逐字节相同（模块层时间戳另验证摘要）。`media/roll/scripts/verify_stable_media.py` 校验 17 个模块与 258 个改动源码；`media/roll/media3.log` 通过 ASS 发布与八组篡改负例。
- 仅 `media/roll/` 持有待联动的 Maven 仓、版本目录、锁及脚本；其锁只更新 `fongmi_media`，不能当成整包锁。`build_media_deps.sh` 已做语法、标签、补丁和发布步骤校验；两次冷构建使用离线缓存、临时镜像及 4 个单独核验的依赖，不代表全新联网环境试跑。未改旧版原生门禁；六个历史增量入口对候选版本均拒绝执行。

### MPV 隔离候选（未进入正式替换）
- `mpv/mpv-joint.patch` 基于 `37da869384c82c30f5c59d12db392916558a887e`，按 FEL、渲染、音频、光盘合入 56 文件，SHA-256 `310368f996147fdfeb81536dd6198ab1a13443786c21ca8d260340282d71f983`。联合树 `git apply --check`、27 项渲染契约、共享的四个 C 单元语法通过，另独立复验五个导航探针和两个回调/输入探针。保留新 stable 源码，勿用旧 override 覆盖。
- `mpv/lower/{dvdnav-r3,bluray-api}/REPORT.md`：两套 ARM 已验证 DVD 和蓝光必需接口、无原有导出丢失。下层 FFmpeg 仍停在 ARMv7 构建前。未验全链路、真机菜单、BD-J、远程 ISO、`/longest` 多片段定位；专门保留这些准入项。后续仅限 `adb -s 192.168.50.3:5561`，上游实测通过后方可按约定提交、推送、合并 dev1、复验、同步 beta 并处理中文 PR/CI。
- 2026-12-30 22:17 CST，依据 RC02 原始索引 `MediaCodecUtil.java:455`、旧定制 `prior/.../MediaCodecUtil.java:383`，保留官方单值方法与本地有序多候选；官方 `MatroskaExtractor.java:133` 保持 HAGC 位 4，自定义延迟读取用空闲位 8，应用引用名称、随包重编。预热/流切换遵循官方 RendererHolder 生命周期，在实际切换路径恢复本地时钟、视频尾部进度保护。
- 分组覆盖构建、编解码、解封装、公共与视图、数据源与协议、核心时钟。此阶段各组只改隔离源，索引保留纯 RC02 参照；先核完整补丁及现有定制，再验证 Maven 产出。

## 选型、证据和边界
- A（2026-12-30）：`third_party/media-lock.json` 与 `scripts/build_media_deps.sh:230,349,457`，17 个 Media3 模块基于 [定制分支](https://github.com/fish2018/webhtv/tree/e3e922d5c01bc0b564849940fe589daf37360d15)，23 个补丁，7 个定制制品记录；nextlib [旧版](https://github.com/anilbeesetti/nextlib/tree/6ff6cf9d0820382b3c233d018c52e4163b09d345)，四项补丁。`ExoUtil`、`CompatFfmpegAudioRenderer` 和诊断调用不能只按类名判断兼容。
- A/B：改用 [Media3 1.12.0-rc02](https://github.com/androidx/media/tree/73b646cf545b31a92bfd90ec697906f319fe5410)（[连续 offload 时间戳和 Session 路由兼容修复](https://github.com/androidx/media/releases/tag/1.12.0-rc02)）与 [nextlib 0.21.0](https://github.com/anilbeesetti/nextlib/tree/d274bea48e3e5f62bde778397084e03d4de1891d)（[PR #258](https://github.com/anilbeesetti/nextlib/pull/258)）。其 gradle/libs.versions.toml 明确配套 1.12.0-rc02，与 MediaLibraryInfo.VERSION_SLASHY 自报一致。统一应用依赖为 1.12.0-rc02-fongmi。取代此前 1.11.2 / 0.19.0 方案；不是每日快照。
- 软解目标为 [FongMi/FFmpeg 9.1](https://github.com/FongMi/FFmpeg/tree/6ce72d7d1b3fc03850fb07df8ac6443e92825e56)，原 `177f090e0503b7e013922ca903bde14b1c375f18`。不能使用 MPV 的重命名 so。nextlib 与 MPV 双方必须分别验证 ARM64、ARMv7。
- 不改则停留在 Alpha 和旧扩展；直接切换官方 AAR 会丢失弹幕、RPU/ASS 及国标解码等本地能力。选择 RC 源码与现有定制差异合并，补丁按实际已吸收、保留、冲突重新适配分类。无新的算法或性能承诺，论文/微基准不是接口兼容证据。
- 边界：媒体源、构建、版本目录、Maven 坐标及校验、必要的直接接口适配与定向回归。不改最低 API 24、默认偏好和其他播放器逻辑。dev1 特有弹幕与 AV3A 诊断另核。

## 验收与回退
- 核对每个源提交、AAR/POM/module/源码包和 ELF 的来源及哈希，检查硬软解、回退、字幕、代理、诊断。双产品与双 ABI 编译，定向测试与仓库门禁，`192.168.50.3:5561` 实播、切换与退出。构建或设备失败不可发布，不以模拟器证明真机色彩与性能。
- 上游通过后才用 guard 中文提交、标签与推送；dev1 必须合并精确上游提交并同机复验。回滚按各阶段恢复标签定位，用 `git revert` 撤回完整依赖单元；不覆盖用户文件或改写历史。

## 实施与证据
- 5561 原上游实播基线：APK `418f56ce3a80377ac548aee5ee4da53a7bc595147a351fc30b7e55bdde4a8d20`，回环 HTTP 提供 HEVC Main10 720p24，Exo 自报 `AndroidXMedia3/1.11.0-alpha01`，`kernel=exo`、软件请求，映射 libavcodec.so 和 libmedia3ext.so。进度 388→4093→10090→13061 ms，127 次呈现窗口约 12.62 s；已正常返回并恢复原播放器设置。基线不是候选验收。
- 新增 `scripts/tests/test_stable_media.py`，旧版刻意红灯（`build/player-full-20261230/review/red-rc.log`）：版本坐标、MediaLibraryInfo 编译常量和 nextlib 传递依赖均不符合新目标。旧双 ARM JNI 能力门槛通过。
- 截至候选准备：`media`、`nextlib`、`mpv` 三个子目录隔离构建，不发布，既有正式制品仍未替换。先复核 Media3 和 nextlib 报告与可复现性，再执行 Exo 合入与验证。

### 原生打包门槛（2026-12-30 22:01 CST）
- [nextlib 的 0.21.0 标签](https://github.com/anilbeesetti/nextlib/releases/tag/v1.12.0-rc02-0.21.0) 指向 `d274bea48e3e5f62bde778397084e03d4de1891d`，但该提交 [build.gradle.kts:36](https://github.com/anilbeesetti/nextlib/blob/d274bea48e3e5f62bde778397084e03d4de1891d/build.gradle.kts#L36) 仍写 0.20.0。按标签和源码锁定并显式修正发布坐标，不从旧制品改名。
- 上游现有包 `418f56ce3a80…` 和 dev1 `c199ab0dc9b8…`：`libexo_ass.so` 不是 `libass.so`，两个 ABI 均无 `ass_*` 动态导出、未依赖 `libass.so`。保留 Exo 原字幕渲染器，另核对候选新库的 NEEDED、许可和页对齐。
- [dev1 原加载失败修复](https://github.com/Silent1566/webhtv/commit/2a56751af065d02fcb2a30db96910653ba657c94)：同 SONAME 不同版本的 C++ 运行时会破坏 MPV 加载。上游只在 MPV assets 有该库，dev1 的 JNI 主目录副本与 MPV 同哈希，ARM64/ARMv7 的 ELF Build ID 与 NDK r29 对应（`ba615e4ff75bc2d8ba1eee93f983e02bc427c433` / `4dcbebec34af5743a8ca1c37483a5c82c8f665e4`）。nextlib 不重复打入运行库，不用 pickFirst 绕过。
- `test_nextlib_does_not_shadow_app_libraries`：旧版正常布局通过；注入 libexo_ass.so、libc++_shared.so、libmvcodec.so 的模拟 AAR 均按预期失败。正式候选及同进程两个方向的播放器切换仍待验。
