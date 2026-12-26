# C-DANMAKU-MODE7：特效弹幕的解析、绘制与验收

## 恢复锚点

- 目标与验收：只适配 CatTV 类 mode 7 动画。轨迹、延迟、透明度与旋转跟随媒体时钟；暂停、倍速和跳转后位置正确；保留旧定位格式与富样式；坏数据不影响下一条。
- 基线：`dev2@585694767030d966f0b24fc1c22c37ed55b35f62`（2026-12-26）。任务守卫保护初始未跟踪的 `.local/`，与本任务无关。
- 已完成：`third_party/patches/media3-danmaku-special-effects.patch` 更新 `ParserUtil`、`Danmaku`、`SpecialDanmakuMotion`、`DanmakuView`，同步生成锁与制品。双端自动回归及制品核验通过。
- 索引：按用户确认，仅将旧条目 `C-TV-DANMAKU-CONTENT-UI` 的失效链接转为原名纯文本，保留任务 ID 与验收记录。
- 交付：`assembleMobileArm64_v8aDebug` 构建的 WebHTV 5.6.0（560）已用 `adb -s emulator-5556 install -r` 覆盖安装。DEX 含特效与跳转恢复代码；设备 `base.apk` 与本地包 SHA-256 一致（`88ad875e4f140a813bf89d9be6bfc74963006276946521420390e63cfd98331a`）。应用 UID 和首次安装时间未变。
- 未验证：真实设备的合成效果和高密度帧耗。建议播放同一份混合弹幕，暂停在轨迹中段、跳回开头、切换倍速并检查淡出后无残影。

## 决策与来源

用户已批准实施 mode 7 特效弹幕，不包含追更、搜索、播放器切换或原生库变更。

| 方案 | 对照依据 | 决策 |
| --- | --- | --- |
| 保持原样 | WebHTV 基线 `media3-ui-danmaku` sources JAR 的 `androidx/media3/ui/danmaku/parser/ParserUtil.java`，`parsePositionedDanmaku` 读取第 4 项字号、第 6 项正文（从 0 计）。 | 不足以表达运动和渐变。 |
| 原样移植 CatTV | [cx342662/CatTV 的 DanmakuXmlParser.kt](https://github.com/cx342662/CatTV/blob/7b82eb8df176db5af333044b09b53c4d4f74b7df/app/src/main/java/com/github/avbox/osc/player/danmu/DanmakuXmlParser.kt#L267-L338)，`setSpecial` / `fillLinePath` 将第 4 项作为正文，依赖另一套渲染模型。 | 字段冲突会误读旧弹幕，且不应引入第二套渲染器。 |
| 适配 WebHTV（采用） | 复用基线 sources JAR 的 `DanmakuView.getCurrentPositionMs`、`drawDanmaku` 与 `third_party/patches/media3-danmaku-rich-styles.patch`。 | 只扩展已识别的数据，沿用原有弹幕池、可见性控制和播放时钟，不改变播放器生命周期。 |

## 解析与绘制边界

- `ParserUtil` 保留旧定位弹幕，包括字符串字号。扩展行读取 0/1 起点、2 透明度、3 秒数、4 正文、5/6 Z/Y 角、7/8 终点、9/10 平移时长和延迟（毫秒）、13 缓动及 14 路径。数字字符串有歧义时，至少 7 项的行要求透明度区间和数值型 Y 角才按扩展处理。
- 扩展的整数字面坐标按 672 × 438 归一化，小数按相对坐标处理。`M` / `L` 路径限制为 2–64 点，分段等时插值；无路径时按起终点插值。拒绝非有限数值、非法透明度、越界时长和错误路径，仅丢弃当前行。不是通用脚本或贝塞尔曲线解释器。
- `Danmaku.specialMotion` 默认为空。特效用当前位置减弹幕时间和配置偏移计算进度，持续至透明度动画和延迟平移均结束。暂停、回退、倍速均复用同一时钟。游标重置、偏移变化或迟到批次触发按池内最长特效时长回查；仅恢复仍存活的特效，普通行仍受原游标约束，不逐帧全池搜索。
- Z 轴绕文字中心旋转，Y 轴以余弦横向缩放近似，不是三维透视。`Canvas` 在 `finally` 中恢复。透明度叠加用户透明度，描边、阴影、投影随正文淡出。特效不套用滚动弹幕的富样式装饰。

## 构建与验收

1. `python scripts/build_media3_danmaku_rich_styles.py --install` 仍以 `1c459371521ff7e771bf527377aa5264c074fcfc` 为锁定基线，在 live/snapshot 之后依次重放 layer、rich styles、special effects。补丁按 LF 应用并计入 `third_party/media-lock.json`。去掉 `--install` 复验一致：编译 17 个 class 文件，保留 31 个无关条目。
2. `app/src/test/java/com/fongmi/android/tv/player/engine/DanmakuSpecialEffectsTest.java` 通过 Robolectric SDK 28 原生位图验证轨迹、偏移、延迟、透明度、暂停、倍速、跳转、迟到及过期。曾复现字符串字号误读、跳转丢失中段、正文消失后投影残留；对应断言从失败转为通过。
3. Leanback 与 Mobile 的 Arm64_v8a Debug 单测各 30 项通过，无失败、无跳过：`DanmakuSpecialEffectsTest` 6，`DanmakuRichStyleTest` 20，`DanmakuControllerTest` 2，`DanmakuViewLayerTypeTest` 2。各任务独立绑定四个测试过滤器，未执行全 ABI 或原生重建。
4. Windows 工作树原有 26 处锁摘要差异均匹配 LF 内容。临时 `core.autocrlf=false` 副本仅覆盖任务内 21 个文件，并给隔离用例提供 Git Bash 运行库。`python scripts/check_repo_invariants.py` 与 `python -m unittest discover -s scripts/tests -p test_agent_verification.py`（45 项）通过，未修改无关锁或验证脚本。

版本 `androidx.media3:media3-ui-danmaku:1.11.0-alpha01-fongmi`。已核对模块内长度及摘要、锁、四个 Java 类型与 12 个 MD5 / SHA-1 / SHA-256 / SHA-512 校验文件。

| 文件 | SHA-256 |
| --- | --- |
| special-effects.patch | `53286b1b7b26bd453b039a7fa1585f7a5615de56890c842e0f67dd6294c5a350` |
| AAR | `72780f21c006f71e173a74c1617e9286e7b84d57f4c784ff13e031392c9105a9` |
| sources JAR | `463f27ed9257cce04200ec41e9fa48cd2be370a7ff3083d2659a4322748e301e` |
| .module | `5bcdee792952c0344458515c12ed8e62a66d119b69405eda453c78b2033f714f` |

## 回滚

用 `git tag --list "recovery/C-DANMAKU-MODE7/*"` 定位本次守卫生成的本地附注标签。核对标签指向任务提交后，用 `git revert <任务提交>` 一次撤回补丁、构建器、锁、Maven 制品及其校验文件、测试和文档。按回滚后的构建器执行不带 `--install` 的校验，并复测原有富样式、控制器及图层。
