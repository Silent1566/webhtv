# P-HEVC-20261230-dev1 — 合并 MPV Main10 ARM64 边缘滤波优化

## Recovery anchor
- 用户授权顺序：先在 5561 验证并发布上游，再在当前工作区合并、同机复验。dev1 起点 `b45e21ad252ed390f80d4537c662b7f7b16f3b88`，合入 Silent1566 已发布的 `01868851b506e95181ddb388734a79fa0e4253c7`；共同祖先 `deee05f18e69fc21cf6b084b82f9b8907928aba2`。
- 范围：HEVC SAO 补丁、脚本、C 对照、ARM64 libmvcodec、相关文档和索引；起始无脏文件。已完成冲突决策、构建、设备复验。保留双亲提交，仅本地收口，不推送 dev1。

## 方案及冲突决策
- 不合并会丢失 [上游实测的滤波优化](P-HEVC-20261230-arm64-sao.md)，直接覆盖则会破坏 dev1 的原生选项读取。采用 `git merge --no-ff --no-commit`，不重新打包其他 native 依赖。保留 WebHTV 定制 Media3、Exo 路线和既有软硬解选择；来源、无改动与整栈升级比较及局限见上游验收记录。
- 上游 `3ac09ad6a697977334f9e056f341d545b7dbcdca` 的 P5 追赶已由 dev1 移植。[MpvPlayer.java](../app/src/main/java/androidx/media3/mpvplayer/MpvPlayer.java) 的 `tryDv5DecoderCatchUp` 继续调用 `nativeStringProperty`，只在自动策略且原生选项仍为 vo / audio 时应用 `decoder+vo`。保留 [两仓验证记录](P-DV5-20261230-mpv-sync.md)，总索引并列两端链接。
- 合并后 4 份 P5 Java/测试及 P5 文档相对第一父无差异；新增 ARM64 库、补丁、脚本、用例、构建说明、上游记录均与第二父逐字节一致。验收要求同一库在 5561 播放 Main10 和 P5 标签样片，确认进度、加载路径及回退。回退时用 `git revert -m 1 <合并提交>`，不改写历史。

## 5561 合并验收
- `com.silent.android.webhtv` Mobile ARM64 debug：`bash ./gradlew --offline` 定向四组 MPV 测试 50 项、assemble、双 ABI 资产与 ELF、仓库不变量和 45 项工具回归通过。APK SHA-256 `c199ab0dc9b8ec70858e9aacfd2800045d887be12f2d47eaba9b3d71abf0d6bb` 与安装包一致。
- `192.168.50.3:5561` 同片回环 HTTP。APK、运行时提取库 `49760caa1c4d76de0597c8cc78008392364b12b3a12997930fde3fa5f563b1e6` 和进程映射路径均核对；两轮同为 PID 3016，均从 VideoActivity 返回 HomeActivity。证据见本地 `build/p-hevc-20261230/dev-{main10,dv5,acceptance}.log`。
- Main10：`VO: [gpu] 1280x720 yuv420p10`，409→4068→9775→12777 ms；SurfaceFlinger 5.23 s 127 次呈现，24 fps，已观测样本解码丢帧 0、累计输出丢帧 41→42→42，音画同步差 0 ms。
- P5 标签：回退过程一次状态重置，之后 `decode=software`、`VO: [gpu-next] 480x270 yuv420p10`，5492→11832→14885 ms；10.47 s 127 次呈现。该段 `observed=false`，不以零计数断言无掉帧，也不证明真实 RPU、色准或 4K60 性能。整片解码增益未证实，内核与逐帧对照见上游记录。
