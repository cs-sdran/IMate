# IMate — Android 八股文背诵

个人离线计算机面试题库，基于 Kotlin、Jetpack Compose、Room、DataStore、OkHttp 和 Kotlin Serialization。资料提取采用 PdfBox-Android 与 DOCX 正文 XML 流式读取。

## 构建与安装

- 支持 Android 8.0（API 26）及以上，compile/target SDK 35，Gradle 8.10.2，JDK 17 或 21。
- 用 Android Studio 打开本目录，配置 Android SDK 并同步 Gradle。标准命令 `gradlew.bat :app:assembleDebug :app:testDebugUnitTest`。
- 当前电脑已安装项目私有 SDK 和 Gradle，可直接在 PowerShell 执行 `./build.ps1`。
- Debug APK 路径为 `app/build/outputs/apk/debug/app-debug.apk`。连接开启 USB 调试的手机后，可执行 `adb install -r app/build/outputs/apk/debug/app-debug.apk`。
- 设备测试 APK 可由 `:app:assembleDebugAndroidTest` 构建，设备在线后运行 `:app:connectedDebugAndroidTest`。

## 使用

1. 在题库手动新增题目，或在设置保存个人 DeepSeek API Key，通过虚构资料测试连接。
2. 在导入页选择 PDF/DOCX，检查本地提取诊断、计划分块及费用估算，确认后开始解析。网络断开、预算不足或中断时显式恢复，可对失败块单独重试、拆分。
3. 审核题目、答案、分类和来源，再确认入库。题干规范化后完全相同的重复题自动保留一条，合并来源并在缺少答案时补充答案；相似题可按需审核。手动新增或编辑也可离线进行。
4. 在题库选择全库或分类开始背诵，随机或顺序固定队列，显示答案后可标熟、跳过、撤销或恢复上次进度。
5. 在设置创建、导出或恢复 JSON 备份。恢复为全量覆盖，会先备份旧库，并清除会话与未确认导入。

## 限制与安全

- 支持有文本层的 PDF 与 DOCX 正文。OCR、老 DOC、复杂版式和自动补答案不属于第一版。
- 文件上限 50 MB、PDF 500 页、提取字符 200 万；DOCX 解压上限 100 MB。
- API Key 存在 Android Keystore 保护的 AES/GCM 密文中。仅选定块文本和分类候选发送 DeepSeek，默认模型 `deepseek-flash`、非思考、单文档预算 1 USD。单价可配置，最终账单以服务商为准。
- 导出为未加密 JSON。外部备份请自行保管。本地自动备份保留最近 7 份；卸载应用会删除应用私有数据。
- 项目是可构建开发版本。真实手机、真实 API 及模型提取质量尚待验收，完整清单在 `docs/test-matrix.md`。

## 资料与记录

- `fixtures/` 包含 50 道合成标注题、普通 PDF、双栏 PDF、DOCX、无文本 PDF、损坏 PDF；使用 `python fixtures/generate.py`（需 reportlab）重新生成。
- `docs/decisions.md` 记录架构与参数；`docs/progress.md` 记录阶段进度；`docs/import-benchmark.md` 记录待测指标。
- `app/schemas/` 保存首版 Room schema。应用数据升级必须提供显式迁移，依赖版本和 schema 版本独立于备份格式。
