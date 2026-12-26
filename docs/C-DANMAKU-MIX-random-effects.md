# C-DANMAKU-MIX：炫动幻彩的随机范围和四种新动效（通用）

## 恢复锚点
- 2026-12-26，`dev2@6021488402e7d11c85aa92c12ba3c187f54a18d1`。用户要求更多效果，并明确选择「全部按勾选范围随机」。守卫限定双端外观、设置、测试、补丁链、锁和对应制品、本文及索引；不改 `.local/`。
- 验收：默认沿用智能匹配；第四档可开随机、勾选非空子集、单选固定；关闭保留范围；同条回放稳定；真实标记和数字、源端特殊动画、旧档及运动预算不受影响。
- 当前：十二项选效、双端设置、预览、原生帧、依赖重放和手机包已验收。以任务守卫 `C-DANMAKU-MIX` 的本地提交和附注标签为交付锚点。未覆盖安装、未进行实片或低性能电视帧耗测试。

## 实施与验收
- `third_party/patches/media3-danmaku-mix.patch` 追加在 Prism 补丁之后。保留锁定基线，不修改片源 Mode 7。`DanmakuConfig` 保存开关和 12 位范围；`DanmakuView` 在生效范围改变时重新测量。`RichDanmakuStyle` 根据正文、时间和来源行号从已选位中稳定取一项，不逐帧抽取；同一条回看稳定，不保证相邻两条不同。关闭随机保留原匹配，并增加国风、节拍、泡泡、星空等触发词。
- `PrismDanmakuRenderer` 新增扇骨与字形摆动、节奏柱、上浮气泡和环绕星点；组合文字整段处理。`RichDanmakuPreview` 用相同绘制路径按选中顺序展示两行，允许动效时轮换。
- 手机与电视共用 `DanmakuSettingPanel`，范围对话框支持单选、多选、全选；空选禁用确定，取消或返回不写入。电视焦点：强度 → 随机开关 → 范围（仅开启时）→ 带框比例。`DanmakuSetting` 关闭保留范围，重置外观恢复默认。
- 旧制品原生帧用例先失败：折扇开合预期 FAN、实得 METEOR。修复新预览截图用例遗漏的异常声明后，Leanback / Mobile ARM64 Debug 定向测试分别通过 47 / 44 项，无失败、错误或跳过。覆盖全部单选、子集、关键词与真实计数、热切换、预览及复杂字符回退、双端弹窗与遥控、旧样式和源端特殊弹幕。
- 证据在 `app/build/reports/danmaku-ui/`：中文夜间 `mix-{before,after}-{mobile,leanback}.png`（1575×1995）同条件对照，像素差异始于手机 y=1524、电视 y=1539。`rich-mix-{FAN,BEAT,BUBBLES,ORBIT}-{a,b}.png` 两帧均有非空差异且在 1280×520 画布内；另有 `rich-mix-preview.png`。
- `python scripts/build_media3_danmaku_rich_styles.py --install` 后无参数重放一致；编译 20 个 class，保留 31 个无关条目。AAR SHA-256 `6eb84a7260ea0d4bfb82826b064fadca312e5ae3791830c4bfd52e2399c6469c`，sources JAR `9baa097b6e372aeabeed200a43b1af8dadff071b8d4a65d6d914bdcf4cae36a4`。
- `:app:assembleMobileArm64_v8aDebug` 成功。APK 229565143 字节，SHA-256 `81d5beff6d8e2efd6908c97ca8fc543e2c63438158af1946c5f5c6792b4f51ff`。核对 33 个 DEX 中的四种效果、范围掩码、双端共用控件与 Mode 7 类，原生库仅 arm64-v8a。

## 评审与选择（查阅于 2026-12-26）
- **保持原样**：A，基线 `third_party/patches/media3-danmaku-prism.patch:88–105,163`、`DanmakuRichStyleTest` 及 [前次任务](C-DANMAKU-PRISM-prismatic-motion.md)。关键词优先、普通白字主要两选一，不符合可排除动效的要求。
- **直接采用平台方式**：B，[Android 多选对话框](https://developer.android.com/develop/ui/views/components/dialogs) 能表达持久多选；[电视导航](https://developer.android.com/training/tv/get-started/navigation) 要求方向键能触达全部可见控件。只处理界面不改变渲染选择，或每次绘制重新抽取，均不能保证范围及回看稳定。
- **WebHTV 适配（采用）**：A，`IntroSkipKinds.java:116`、`DanmakuSettingPanel.java:189–197,405–432,875` 和 `DanmakuSetting.java:153–165,516,563`。保留单独的开关和范围；默认关闭、全选，关闭随机不清除勾选。使用稳定的效果位，测量时按弹幕身份选取，预览和播放复用范围及绘制逻辑。
- 新效果为折扇开合、音浪节拍、泡泡上浮、星环绕字。轨内局部绘制，复杂字符不拆，系统减弱动效、同屏二条与掉帧保护继续有效。风险在旧缓存、遥控回焦、异常偏好和组合文本，须分别验证。
- 本地原创，复用 WebHTV 的 Media3 补丁链，未引入外部代码、协议或依赖，无同功能上游 PR、撤回或论文基准。

## 回滚
关闭随机恢复智能选效；如需完整撤销，按 `recovery/C-DANMAKU-MIX/*` 定位并整体 revert 该提交（含补丁、构建器、AAR、源包、元数据、校验及锁），再运行无参数重放与双端定向测试。
