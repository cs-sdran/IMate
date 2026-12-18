# 验收测试矩阵

## 可在构建机运行

| 测试 | 覆盖 |
| --- | --- |
| `StudyQueueReducerTest` | A/B/C/D、固定队列、删除当前位置、撤销、结束、重随机种子、管理变更 |
| `PipelineTest` | 分块覆盖与重叠、锚点引文验证、归一化、代码缩进保留 |
| `DeepSeekClientTest` | JSON 外层与内层、空答案、截断、错误结构、MockWebServer HTTP/auth |
| `BackupCodecTest` | JSON v1 往返、未知版本及错误数量拒绝 |
| `RoomFlowTest` | Android 仪器测试：字面通配符搜索、题状态事务、双击守卫、撤销、分类迁移 |

运行 `./build.ps1 -Tasks ':app:assembleDebug', ':app:testDebugUnitTest', ':app:assembleDebugAndroidTest', ':app:lintDebug'`。

2026-12-18 最终构建记录（Windows / JDK 21 / SDK API 35）：

- `assembleDebug` 成功，APK 27,759,680 字节，APK v2 签名验证通过。
- `testDebugUnitTest` 成功，8 个测试，0 失败、0 错误。
- `assembleDebugAndroidTest` 成功；`RoomFlowTest` 尚未连接设备执行。
- `lintDebug` 成功，0 错误、3 警告。警告位于 PdfBox 间接依赖 BouncyCastle 1.72 的信任管理器实现，应用的 DeepSeek 客户端使用 OkHttp 默认 TLS 验证，未配置自定义信任管理器；真机安全与依赖复核仍保留在 M7。

## 待真机执行

| 手册范围 | 结果 | 待执行场景 |
| --- | --- | --- |
| M0 | 未执行 | 安装、启动三入口、Key 保存清除、真实 PDF/DOCX、虚构 API 请求 |
| L-01–09 | 未执行 | 分类唯一、搜题答、合并与删除迁移、批量回滚、重启、飞行模式 |
| S-01–12 | 部分 JVM 覆盖 | Room 仪器测试、实际 UI、连点、旋转/进程停止、长文本滚动、暗色字号 |
| M3 | 部分 JVM 覆盖 | SAF 云文件、本地暂存、PDF 逐页、DOCX 表格、缺页、扫描与坏文件 |
| M4 | 部分 Mock/JVM 覆盖 | 真实 API、断网、429、超时未知计费、预算耗尽、缓存零调用、重启续跑 |
| M5 | 未执行 | 审核编辑、重复决策、人工合并拆分、双击确认、异常来源和跨块 |
| M6 | 部分 JVM 覆盖 | 本地/SAF 导出恢复、损坏备份、真机 Keystore、升级 |
| M7 | 未执行 | 真实端到端、10k 性能、AI 质量与费用、签名升级、录屏 |

目前 adb 检测无连接设备，用户确认暂时无法连接。上述未执行项不计通过。

## 0.1.1-dev 自动去重回归

- JVM：新增题号、大小写、问号、版本号及相似题的规范化去重边界用例，9 个 JVM 测试全部通过。
- Room 仪器测试：新增同批重复、已有题归并、状态和答案保留、来源追加、幂等提交的用例。设备测试 APK 已构建，仍待真机执行。
- APK 包名和签名证书与 0.1.0-dev 一致，Room schema 文件 SHA-256 与前版一致，无 schema 迁移需求。
