# pc-borrow-b3：播放器增强三件套与豆瓣+TMDB 相关视频聚合

基线：2026-12-20，Android `dev2` / `bc7f86a5595119f8a73c7907bf62c4976a062b72`。用户要求完成剩余 P1 计划后再统一进行模拟器验证；仅修改 App 层纯策略与测试，不改 Player 内核、协议、数据库与依赖，PC 工作树只读。

## 依据与取舍

| 证据（PC 提交与 Android 现状） | 保持现状 | 直接移用 PC 版 | Android 方案与验收 |
|---|---|---|---|
| WebHTV-PC `28fbc62648a80eb41260c1792a3d03b1bfdc6d8b` 的 `lib/core/related_videos.dart`；Android `MetadataRepository` 暂无豆瓣相关视频合并策略 | 豆瓣与 TMDB 视频结果无统一去重顺序 | Dart `TmdbVideo`/`MetaFieldRule` 与 Android `_sourceRules`/`MetadataFieldRules` 模型不同 | 新增 `RelatedVideoPolicy`：按站源优先级顺序合并豆瓣/TMDB 相关视频，基于规范化身份/播放地址去重，可选 priority 模式命中即止，并过滤空地址与非法条目。 |
| WebHTV-PC `c1efe090d13383a6bd5b405d2471916b1c3ef0a6` 的 `lib/core/voice_enhancement.dart` 与 `lib/core/anime4k.dart`；Android `MpvLutShader` 与 `PlayerManager` 现状 | 无对白均衡/归一预设策略与 Anime4K 白名单校验常量 | PC 依赖 Flutter/Mpv 属性写回与 Windows 路径分隔 | 新增 `AudioEnhancementPresets`（关闭/轻度/标准/影院对白 + 可选 `dynaudnorm`，直通格式 `spdif-*` 自动跳过滤镜）；新增 `Anime4kPresetPolicy`（v4.0.1 六文件 SHA-256 白名单、档位文件表、Linux 绝对路径参数构造与错误特征识别）。 |
| WebHTV-PC `c1efe090` 的 `lib/core/media_spec.dart`；Android 详情页线路/选集缺少来源媒体规格标注策略 | 选源前无 4K/HDR/HEVC/Atmos/5.1 等规则标注 | PC 的 Flutter Badge 组件不直接适用 | 新增 `MediaSpecBadgePolicy`：仅扫描线路/选集/备注描述前 8 条（每条截断 1024 字符），排除域名/URL 查询参数干扰，按分辨率/编码/HDR/音频编码/声道/Atmos 分组取最高优先匹配；播放实测到达后按维度抑制冲突来源标注。 |

## 实现范围

- `RelatedVideoPolicy`：相关视频条目身份归一化、合并去重与来源优先级裁剪。
- `AudioEnhancementPresets`：对白增强三档裸滤镜串（浮点安全 `%3%`/`%4%` 回读写法）、与 `dynaudnorm` 组合及 `spdif-*` 直通跳过滤镜判定。
- `Anime4kPresetPolicy`：固定六文件 SHA-256 白名单、性能/均衡/高画质档位配置、绝对路径参数转义构造、错误信息识别。
- `MediaSpecBadgePolicy`：媒体规格徽章规则表、描述解析与播放态实测覆盖抑制逻辑。
- 4 个对应 JVM 单测类。

## 验证计划

- Mobile / Leanback arm64 定向 JVM 回归（4 个新增测试类）。
- `python3 scripts/check_repo_invariants.py` 与 `python3 -m unittest discover -s scripts/tests -p "test_agent_verification.py"`。
- `git diff --check` 与 `task_guard.sh check`。

## 验证结果

| 验证 | 结果 |
|---|---|
| Mobile arm64 定向单测（4 个新增策略测试类） | PASS（9 tests，0 failures / errors / skipped） |
| Leanback arm64 定向单测（同上 4 类 + 电视端编译） | PASS（9 tests，0 failures / errors / skipped） |
| `python3 scripts/check_repo_invariants.py` | PASS |
| `python3 -m unittest discover -s scripts/tests -p "test_agent_verification.py"` | 45 tests，OK |
| `git diff --check`、`task_guard.sh check` | PASS |

日志保存在 `/tmp/pc-borrow-b3-tests.log`（本机临时日志，不入库）。

## 未覆盖与回滚

- `pc-borrow-b4-wiring` 已完成四项策略接线：`MpvPlayerEngine.applyAudioEnhancement`（读取 `audio-out-params/format` 直通跳过并写入 `af`）、`MpvPlayerEngine.applyAnime4kShaders`（白名单校验并写入 `glsl-shaders` 且异常清空）、`TmdbDetailActivity.deduplicateRelatedVideos`（相关视频规范化去重）与 `TmdbDetailActivity.resolveCurrentSourceMediaSpecs`（线路/选集/文件名/备注解析来源规格）；`PcBorrowB4WiringTest` 双端通过。
- 无数据迁移。出现异常时整笔 `git revert` 本任务提交，并使用 `recovery/pc-borrow-b3/...` 本地注释标签定位。
