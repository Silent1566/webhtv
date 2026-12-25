# MDBList 评分在旧版 Android 上消失

## Recovery anchor

- 目标：让 5555（Android 9 / API 28）上《两京十五日》（TMDB TV 333920）的详情页恢复可用评分，不改已保存的 Key、评分顺序或聚合规则。
- 根因：MDBList 返回 HTTP 200 后，`MdblistService.readBoundedUtf8` 的 `ByteArrayOutputStream.toString(Charset)` 和 `MetadataRatingParser.parseVotes` 的 `BigInteger.longValueExact()` 在这台设备上均触发 `NoSuchMethodError`，使元数据任务在渲染前中断。
- 修复：响应改用 UTF-8 字符集名称重载；票数经原有舍入和范围校验后用 `longValue()` 转换。未改响应大小限制、评分聚合或详情展示。
- 回归：`MdblistServiceDeviceTest` 使用离线 HTTP 200 响应，两处异常分别在 5555 复现，最终两项通过。全量设备测试打包被其他既有用例的编译错误阻塞，使用仓库外的 Gradle init 脚本只构建了此测试类。手机和电视版定向评分单测及仓库检查均通过。
- 实测：5555 保留数据覆盖安装手机包后，同站源《两京十五日》详情页显示 TMDB 7.167/10、豆瓣 6.5/10、IMDb 5.9/10、Trakt 77% 和 MDBList 3.9/10。安装前后数据源配置及 Key、评分规则、元数据启用状态一致。
