# E-DEVRC-20270101：本地合入已验收 Exo，保留 dev1 扩展

## Recovery anchor
- 用户要求只合已完成部分，明确继续适配并合入 dev1，授权此次双 ABI 本地重建与打包，不发布、不推送、不开 PR/远程 CI、不上机。起点 dev1 a310603ea764db6cfbf2970a41145138e82b86ea，共同祖先 01868851b506e95181ddb388734a79fa0e4253c7，唯一上游提交 d230a635715a48110a95fd952a6bb5c3bc2128ea（本地 Silent1566，采用其 Exo 依赖单元并适配分支差异）。
- 沿用 [上游验收评审](E-FULL-20261230-stable-media.md)。不改则保留旧依赖；直接采用上游成品会丢失 [DanmakuSetting](../app/src/main/java/com/fongmi/android/tv/setting/DanmakuSetting.java) 170、582 的 sanitizePrismMask、setPrismRandom 和双架构 av3a-stats，已实查新旧 AAR。
- [特效实现](../third_party/patches/media3-danmaku-mix.patch)（本地 `ece73ca5a1dbbde6b2471dfb6a00909efd5f440c`） 与 [原生音频诊断](../third_party/patches/nextlib-av3a-diag.patch)（本地 `c5caa5caea08fcf3f21eb7176aa57b1e00f8d718`） 需保留。采用分支增量补丁，基于 [Media3](https://github.com/androidx/media/tree/73b646cf545b31a92bfd90ec697906f319fe5410) 与 [nextlib](https://github.com/anilbeesetti/nextlib/tree/d274bea48e3e5f62bde778397084e03d4de1891d) 的上游适配后像。不得用旧坐标二进制冒充、删调用者或放松校验。
- 先用独立工作树合并，核实新旧弹幕 API、双 ABI 音频诊断和断言、锁/重放与四变体打包。未通过不推进 dev1。MPV、本地许可限制及其他未验改动保持原状。回滚：合入前保留原 dev1，合入后按恢复标签对合并提交 git revert -m 1，不重写历史。
- 2027-01-01 14:32 CST：本地 pack-objects → index-pack 导入唯一上游提交，合并树 `local/dev1-exo-rc02-20270101` 已置 MERGE_HEAD；原 dev1 不动。共享冲突：索引保留两条历史；构建采用新版校验后重放补丁，取代旧版硬编码列表；锁以精确上游为基线，等待分支制品摘要后再完成。
- 新增 `scripts/tests/test_dev1_rc02.py`，在未适配的新版上得到预期三项失败：缺少 Prism mask、ARM64 与 ARMv7 均缺诊断生产端（消费者见 NativeAudioLogTap.java:73）。其他合入应用源码仅限五处 Exo API 适配，MPV assets / 原生锁无变化。
- 2027-01-01 15:53 CST：弹幕候选已独立复核。[分支增量](../third_party/patches/media3-rc02-dev1-danmaku.patch) 对 RC02 前两层补丁后像 `git apply --check --index` 通过，仅 9 份弹幕 Java。当前 Maven 发布的 27 份 Java 和 44 个类逐字节等于原 dev1；额外 AAR 条目逐字节等于上游 RC02；原 353 项 API 无缺失。
- 离线缺少 Media3 自身构建所用 AGP 9.1.1 和 OkHttp 4.12，采用本地 classpath（OkHttp 5.4.0、annotation-jvm 1.9.1）编译全部 Java；无分支补丁时与 RC02 的 40 个类逐一相同。按上游 ZIP 标志和各目录内文件顺序归档，先验证原 RC02 的 AAR、sources 和 module 可逐字节复现，再以相同规则归档分支类与源码。未运行 Media3 Gradle 发布。最终 AAR `610a84ed6979ec943aff7f2b7044b9a5f63ab8d86be3aa357f252f84193c213e`，摘要以 [锁](../third_party/media-lock.json) 为准。
- `verify_stable_media.py` 校验 17 个模块及 264 个源后像；弹幕回归和 `test_verify_exo_ass.py` 19 项均通过。
- 2027-01-01 16:24 CST：双 ABI 诊断产物 AAR `ab151ef3de8c46372664ded7bbd17ea42e6f1ff41bb940ba3bd29abfe8c3d64e`、20 份 Maven 文件和校验确认，帧复用、直通、排空和每线程 `av3a-stats` 保留；实测两架构 AV3A C_FLAGS 最末为 `-O3 -UNDEBUG`。独立运行 `verify.py`：每架构 7 ELF、16 KiB、API 23 导入解析、27 JNI、50 ASS 导出、37 解码器通过。两项制品回归、5 项稳定性、45 项治理测试及 AVS3 契约 JVM 3 项通过。首次补丁修改共享 CMake 入口会影响 Expat，要求只在 AV3A 调用处传参；不改已构建制品。
- 首次应用构建失败在缺少 Kotlin 2.3.20 和 Biometric 1.1.0，补齐后通过应用主码编译；测试编译仍缺 AndroidX test monitor。仅在本地临时 init 中优先读取文件缓存，不覆盖项目内 Media3 或 nextlib 坐标。 测试依赖和 Chaquopy 插件均改走只读本机缓存，未修改项目版本或仓库设置。

## Checkpoint 1：2027-01-01 16:42 CST，dev1 离线合入验收

- 精确合并父提交：dev1 `a310603ea764db6cfbf2970a41145138e82b86ea` + 上游 `d230a635715a48110a95fd952a6bb5c3bc2128ea`。差集 479 路径：上游 475，加分支两份增量、[制品回归](../scripts/tests/test_dev1_rc02.py) 和本文。未合入 MPV/图形、AAC 或预载实验。
- [音频增量](../third_party/patches/nextlib-rc02-dev1-av3a.patch) 最终摘要 `bb30951849f3100c29035e78f530aac5831a5acced1742a4ddcf5b1b267a76b5`。本机基树重放主补丁后再应用增量，40 个输入指纹 `f9709cb9affd9bac0f06a6ffbfae885e6ce93cdca66ce3956e1ded0b508c9eda`，JNI 源与 sources.jar 一致。仅 AV3A 调用传断言参数；双 ABI 已用 Expat 静态库与上游逐字节一致。未宣称整套原生库可跨路径逐字节复现。
- 手机 ARM64 调度、诊断和弹幕 5 组定向单测 46 通过、0 跳过；手机与电视 ARM64、ARMv7 四个 debug APK 离线构建通过。逐包 `verify_avs3_contract.py`、`verify_exo_ass.py`、实际 DEX 弹幕接口、JNI 诊断与许可均通过，每包 10 个 MPV 库比对原资产无变化。仅离线验证，不代表真机播放或切核通过。
- 任务守卫、仓库不变量、非补丁空白检查通过。构建和验证日志在本地 `build/dev1-exo-rc02-local/`（`gradle-dev1-3.log` 含单测和手机 ARM64；`gradle-dev1-4.log` 完成其余三个变体；`dev1-packed-*.log` 复核安装包），不提交构建目录。
- 下一步：本地守卫提交后，在洁净 dev1 仅快进至上述双父提交的合并结果。恢复标签前缀 `recovery/E-DEVRC-20270101/`。RELEASE-HOLD 继续有效；不外发。
