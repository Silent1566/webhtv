# Nextlib Media3 RC02：非 AGP 本地构建

**先核权，再使用。** FFmpeg 9.1 源码 `dependency/avs3a/include/avs3_dec_lib.h:2–6`
（Huawei，2023）明确要求使用该文件须符合 [UHD World Association Code Sharing Policy](http://www.theuwa.com/UWA_Code_Sharing_Policy.pdf)。
`third_party/avs3-hpm/LICENSE.HPM:12–18` 将使用、再分发限制在中国 AVS 工作组标准开发及相关测试与推广等目的，另有署名、免责声明等条件。
不得据源码公开、GPL、附带 notices 或本地校验通过推定有权构建、使用或分发。确认适用政策、专利及各组件许可前不要执行入口或发布。

## 入口合同

`scripts/build_media_deps.sh` 负责按 `third_party/media-lock.json` 检出 nextlib
`d274bea48e3e5f62bde778397084e03d4de1891d`，按序应用 `third_party/patches/nextlib-rc02-webhtv.patch`
（SHA-256 `aeb80feccaf257cc5b97bfcc3080a69d27d765f4bcb7441dc28e5313e2c09b76`）及增量
`third_party/patches/nextlib-rc02-dev1-av3a.patch`（SHA-256 `bb30951849f3100c29035e78f530aac5831a5acced1742a4ddcf5b1b267a76b5`），
再传入三个绝对路径：

```sh
bash "$ROOT_DIR/third_party/nextlib-media3ext-compat/rc02/build.sh" "$ROOT_DIR" "$NEXTLIB_DIR" "$publish_repo"
```

第三参为独立空的本地 Maven 暂存目录。脚本不修改 checkout，不调用 Gradle/AGP、安装 SDK、复用旧 `.so` 或上传。
`prepare.py` 校验锁、补丁后源码指纹及 FFmpeg AVS3 补丁，在 `$ROOT_DIR/.gradle` 的全新临时目录中展开源码；每次退出清除该目录。
以上游标签和锁定的版本为准，不使用上游 `build.gradle.kts` 的旧 `0.20.0` 占位版本。

## 主机与输入

- Linux x86_64，Bash，GNU tar（gzip/xz/bzip2）、patch、sed、make、binutils/readelf、C/C++ 主机工具链、curl、Perl、Python ≥3.11，
  pkg-config、gperf、nasm、Meson（参考 1.11.2）、Ninja（参考 1.11.1）。JDK 21（参考 JBR 21.0.10）在 PATH 或 JAVA_HOME。
- ANDROID_HOME 或 ANDROID_SDK_ROOT 中预装 Android `platforms/android-37.0/android.jar`、NDK r28c `28.2.13676358`、CMake `3.22.1`。
  SDK 和工程目录避免空格及 shell 特殊字符。需足够磁盘容纳两套串行原生构建。
- `inputs.lock`：16 个源码包及 18 个 JVM 输入，逐项 SHA-256。Maven 坐标按 group 路径、artifact、version 解析；
  AndroidX 使用 Google Maven（同哈希 Aliyun Google 备用），其余使用 Maven Central。可先命中 `GRADLE_USER_HOME` 下校验过的模块。
  默认按摘要缓存到 `$ROOT_DIR/.gradle/nextlib-rc02-inputs`，可设绝对路径 `NEXTLIB_CACHE`。`NEXTLIB_OFFLINE=1` 仅禁止此清单下载。
- `scripts/build_avs3_native.sh` 另按 `avs3_video.decoder` 校验 uavs3d，离线需预置 `build/avs3-native/cache/uavs3d-<commit>.tar.gz`；
  HPM 由 `scripts/build_hpm_native.sh` 使用仓内 `third_party/avs3-hpm` 和 `avs3_video.high_decoder`。
  `ffmpeg-avs3.patch` 仅对独立 FFmpeg 源码应用一次。依赖校验不匹配应先核查来源，不应跳过校验。

## 输出与验收

Kotlin 2.3.20、Java/JVM 17，编译使用官方 Media3 `1.12.0-rc02`。`package.py` 生成 `io.github.anilbeesetti:nextlib-media3ext`
的 AAR、sources JAR、POM、Gradle module 及 16 个校验文件；两份元数据均依赖 `1.12.0-rc02-fongmi`。
增量补丁在 AV3A CMake Release 下保留 `-O3 -UNDEBUG`（后者为最后一个 NDEBUG 切换），并保留复用帧、直通复制、`swr` 排空及按解码线程隔离的每窗口统计。`verify.py` 在复制到第三参前检查元数据、notices、双 ARM ABI 各 7 个 ELF、API 23 强符号解析、16 KiB 对齐、JNI 与 libass 导出，还检查编译标志、窗口诊断及直通/排空二进制标记。
这些检查不替代锁中产物摘要的独立比对、App 联编、设备验收或授权审查；工具链、路径等差异可能影响字节级结果。
