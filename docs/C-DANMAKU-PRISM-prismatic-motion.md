# C-DANMAKU-PRISM：炫动幻彩（通用 / Media3）

## 恢复锚点
- 2026-12-26，`dev2@f891fbee7750d0fd9ef9df301adea35291eb68f7`。用户选择新增第四档「炫动幻彩」，授权自行判断重写范围。已选只扩展富样式；无默认开启、无网络分析，不改轨道、字幕或特效源协议。`.local/` 由守卫保护。
- 验收：双端显式选择、持久化、遥控可达；同一普通弹幕在第四档可见不同字形运动，暂停/回看确定，预览与播放器同一绘制实现；旧三档、系统减少动画、掉帧保护及 Mode 7 正常。
- 当前：第四档、同源预览、持久化、重放与双端定向测试完成。下一步可在设备上用同一片段对比第三、第四档的可读性和帧耗。

## 设计决策与依据
截至 2026-12-26 查阅以下源码、测试及一手资料。

| 选择 | 依据与权衡 |
| --- | --- |
| 保持原样 | A：`third_party/patches/media3-danmaku-rich-styles.patch` 的 `RichDanmakuRenderer.draw` 与 `DanmakuView.drawRichDanmaku`；`a5ff36eefdd121f5695ee0c682cf2150ac6a7c54` 及后续 TV 修复 `a1aed54c41ece1e275dd22c89bf6c27ddad1845b`。已有框扫光、星点、图标缩放与完整可见窗口，正文整行绘制；不能满足逐字动效。 |
| 原样套用外部动画或把普通行转成 Mode 7 | B：[Apple 信息文字动画](https://support.apple.com/zh-cn/guide/messages/icht7316c157/14.0/mac/26) 的波纹、爆发与 [Aegisub ASS](https://aegisub.org/docs/latest/ass_tags/) 的逐字填色给出视觉参照，不提供本项目的媒体时钟或防碰撞策略。A：`f891fbee7750d0fd9ef9df301adea35291eb68f7` 的特殊池坐标渲染不适合代替滚动轨道，拒绝移植。 |
| WebHTV 适配（采用） | A：`DanmakuSetting` → `DanmakuSettingPanel` → `DanmakuConfig` → 测量 → `drawRichDanmaku`。新值 3，保持旧值与默认值；新增 `third_party/patches/media3-danmaku-prism.patch` 放在原补丁链末尾，保留源 JAR 和 AAR 可重现性。普通短句按真实标记、内容和稳定分配选效；带框比例仅管装饰框。弹幕不离轨，不凭空增加点赞。 |

本地原创扩展，不导入第三方代码、特效资源或新依赖，无对应上游 PR、撤回记录或论文基准。`DanmakuRichStyleTest`、`DanmakuSpecialEffectsTest`、`DanmakuSettingTest` 和 `DanmakuDialogFocusTest` 为针对性证据。主要风险是逐字破坏复杂字形、增加帧耗或遮盖相邻行；只在适合的短串逐字绘制，复杂文本保留整行排版。保持动画预算和掉帧退让，不作未测量的性能承诺。

## 实现与验证

- `DanmakuSetting` 和 `DanmakuConfig` 将上限放宽至 3；`DanmakuSettingPanel` 及两端布局新增第四项和同源双行预览，沿用旧偏好。电视遥控可从第三档向右切换，再到带框比例并返回。静态档及系统关闭动画时不播放预览动画。
- `RichDanmakuStyle` 只为普通滚动池的短消息（至多 32 个 UTF-16 单元）选效。真实火焰、爱心优先，再匹配笑声、高能和爆发等关键词，其他按原色、框型或文本与时间的稳定散列分配。带框比例设为 0 时普通白字也能动。
- `PrismDanmakuRenderer` 绘制极光、星光、双向电弧、火星、波浪、流星、晶面反射和冲击波。仅 2–12 个连续基本汉字的波浪和电弧逐字抬升，其他文本保留整行塑形。重复播放沿用媒体时钟与完整可见窗口；同屏最多两条，掉帧或超额时无框普通行回退到原文绘制，特殊池独立。
- 旧包三项红灯：配置和偏好把 3 截回 2，普通白字对照帧相同。新包 ARM64 Debug 双端定向回归 72 项通过（电视 37、手机 35），无跳过；覆盖八类效果、组合字符、计数、重复取帧、回退、Mode 7、偏好和遥控。修正了预览在前三档无框时可能留空的问题。
- Robolectric 原生绘制证据在本地 `app/build/reports/danmaku-ui/`。对照 `rich-prism-before.png` 与 `rich-prism-after.png`（1280×520，1200 ms，带框比例 0%）；`baseline-danmaku-{mobile,leanback}-rich-on.png` 与 `danmaku-{mobile,leanback}-prism.png`（中文夜间 600×760 dp、420 dpi）。两端均可见第四档和两条示例，白字变为渐变波浪。
- 扩大设置测试时，电视 `DanmakuSettingTest.java:234` 删除临时字体的断言失败；隔离检出上述未改动基线，同一测试同一行也失败。未改字体代码或绕过断言。未进行设备安装、实片或低性能电视帧耗测试。
- `python scripts/build_media3_danmaku_rich_styles.py --install` 后无参数重放一致；20 个 class 编译、31 个无关条目保持。AAR SHA-256 `778524e4ac4f43dbcddcd2eca486f7bc0d8d53c416fa599f02c3e988a9cf8b00`，sources JAR `ab28cfaa056d59f82229e1cb499a007e6ec9940d515a36133f602304525eb774`。
- `:app:assembleMobileArm64_v8aDebug` 成功，APK SHA-256 `f08ee6d3699e0c7150cbaea70d8ed43c3d7b885b72a5cf4c9c7d4bfedf4a0e01`，DEX 可见新绘制类、预览、第四档及 Mode 7。提交及附注标签以守卫 `C-DANMAKU-PRISM` 的本地记录为准。

## 回滚
选择前三档即可停止新样式。发布回退以 `recovery/C-DANMAKU-PRISM/*` 定位任务提交，整体 revert 设置、测试、文档、补丁、构建脚本、锁及 15 个 Maven 文件。执行 `python scripts/build_media3_danmaku_rich_styles.py` 和双端回归复验。
