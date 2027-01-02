# TD-20270102 · WebHTV 本地 APK 冒烟验证

## 决策

用户已同意固定 TinyDroid v0.11.5，先验证手机版，保留现有模拟器和真机验收。此改动只涉及开发工具。应用代码、播放器依赖、发布流程和设备分配保持原样。

| 选项 | 收益与限制 |
| --- | --- |
| 保持现状 | [现有安装脚本](../scripts/build_arm64_debug_install.sh) 可以覆盖安装到指定设备，每次页面检查都要占用设备。 |
| 直接运行上游 | [v0.11.5 使用说明](https://github.com/zhinea/tinydroid/blob/v0.11.5/docs/usage.md#developing-with-adb) 支持 ARM64、可调试应用的 ADB 输入和控件树。需要手动管理单实例、启动、端口、断言和清理。[主分支](https://github.com/zhinea/tinydroid/blob/main/docs/usage.md#one-device-per-computer) 已限制虚拟机运行。 |
| 采用本地封装 | 复用 [Mobile ARM64 Debug](../app/build.gradle) 与上游[固定发布包](https://github.com/zhinea/tinydroid/releases/tag/v0.11.5)，校验 SHA-256，单机排队，隔离网络、ADB 和数据，自动验证页面并留存结果。只覆盖 Android 11 的部分行为。 |

采用第三项。按[该版许可](https://github.com/zhinea/tinydroid/blob/v0.11.5/LICENSE)使用，商业用途须取得授权。只缓存官方压缩包，仓库不分发运行时。上游升级需要重新评估平台支持和许可。

## 验收和回退

- 使用现有可调试 ARM64 APK，覆盖安装，验证首页、搜索框、返回、设置页，并保存截图、控件树和日志。
- 可选播放检查使用系统工具生成 [testsrc2](https://ffmpeg.org/ffmpeg-filters.html#allrgb_002c-allyuv_002c-color_002c-colorchart_002c-colorspectrum_002c-haldclutsrc_002c-nullsrc_002c-pal75bars_002c-pal100bars_002c-rgbtestsrc_002c-smptebars_002c-smptehdbars_002c-testsrc_002c-testsrc2_002c-yuvtestsrc) 测试片，通过已验证的 [ACTION_VIEW 入口](../app/src/mobile/AndroidManifest.xml) 播放，检查首帧和前进的进度。该检查只消费现有日志，不更改播放器或依赖。
- 安装失败、缺失控件、崩溃、超时或隔离环境不可用时返回非零。结束后清理临时设备、ADB 与解压文件。保持宿主 ADB 和其他设备不变。
- 使用现有构建脚本按需生成 Debug APK。TV、投屏、联网、硬解、HDR 和性能继续在分配设备或真机复验。试跑中电视版两次在 DLNA 初始化时崩溃，暂不纳入本地通过标准。
- 停用时继续使用原远程入口。彻底移除可回退本次提交，在没有本地任务时删除自己的运行时缓存和验证结果。

## 使用方式

适用于 Linux x86-64，需具备可用的 bubblewrap 用户命名空间、Python 3.12+、curl、flock、Android SDK 的 adb 和 aapt。脚本会查找 PATH、ANDROID_HOME、ANDROID_SDK_ROOT、`~/android-sdk` 和 `~/Android/Sdk`。可选播放检查另需系统 ffmpeg 支持 libx264。

```bash
# 新代码验收，排队构建并验证
bash scripts/build_arm64_debug_install.sh --tinydroid

# 快速复测现有输出，默认读取 app/build/outputs/apk/mobileArm64_v8a/debug/ 下的 APK
python3 scripts/tinydroid_smoke.py

# 选用其他手机版调试包，附加本地 H.264 验证
python3 scripts/tinydroid_smoke.py --apk /path/to/app-mobile-arm64_v8a-debug.apk --playback
```

构建入口等待同一用户的本地构建锁和 Gradle BUSY 状态消失，使用 `--no-daemon`。本地模式拒绝指定远程序列号、自定义 ADB 或跳过排队。已有 APK 入口不会构建，也不会判断源码是否更新。

同一用户的各工作区共享 `~/.cache/webhtv-tinydroid/` 下的队列锁和约 36 MiB 的压缩包，每次使用前校验。若已从外部启动 TinyDroid，请先等其退出。首次下载需要访问 GitHub，也可预先将官方 `tinydroid-v0.11.5-linux-x86_64.tar.xz` 放入缓存目录。

每次运行新建临时设备，关闭遥测和外网，使用隔离网络中的 `127.0.0.1:5555`，通过 `adb install -r` 覆盖安装。运行结束后不保留应用数据。不同运行的结果分别保存在 `build/tinydroid/<时间和随机后缀>/`，包含 PNG、XML、`tinydroid.log`、`logcat.txt`。失败时优先看最后一个控件树和可用的 `failure.png`，不会自动连接远程设备。

通过表示当前 APK 已完成列出的操作。截图供人工核对，未做像素基准比对。开启 `--playback` 后还要求出现首帧、播放状态和至少 1 秒的进度增长。离线空配置可能产生数据源地址为空的告警。测试不覆盖在线内容、录音、音质或真实硬件解码能力。

## 2027-01-02 实测

本机复用 WebHTV 5.6.0 手机版 ARM64 Debug 包，首页、搜索、返回、设置四步通过。H.264 测试片有首帧，进度由 51 ms 增至 1628 ms，截图可见测试画面。已回收临时设备和测试片，未接入远程设备。

脚本测试 10 项、仓库验证测试 45 项和仓库不变量检查通过。构建队列、任务选择和远程参数通过模拟命令验证，本次未重新打包。

## 来源与合并记录

感谢 [zhinea](https://github.com/zhinea) 和 [TinyDroid](https://github.com/zhinea/tinydroid) 的贡献者提供 Android 兼容层及 ADB 测试接口。v0.11.5 指向 [发布准备 PR #68](https://github.com/zhinea/tinydroid/pull/68) 的[合并提交](https://github.com/zhinea/tinydroid/commit/eb23f982ce6aef157e8b3925f749aabb4f24c031)。WebHTV 脚本调用该版本的 Linux 发行包，未移植该 PR 的源码。

`dev1` 已同步 [beta #720](https://github.com/Silent1566/webhtv/pull/720) 的合并点 `f8f583bbc28c49ae1cfcb90c437ecd1e2db012a7`。同步本身没有引入文件差异，保留此前的 TMDB 详情页修复和本地验证工具。
