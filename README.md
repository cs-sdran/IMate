# IMate — Android 八股文背诵 v0.2.2-dev

个人离线计算机面试题库，支持通用八股与项目专属题库。基于 Kotlin、Jetpack Compose、Room、DataStore、OkHttp 和 Kotlin Serialization。资料提取采用 PdfBox-Android 与 DOCX 正文 XML 流式读取。

## 构建与安装

- 支持 Android 8.0（API 26）及以上，compile/target SDK 35，Gradle 8.10.2，JDK 17 或 21。
- 用 Android Studio 打开本目录，配置 Android SDK 并同步 Gradle。标准命令 `gradlew.bat :app:assembleDebug :app:testDebugUnitTest`。
- 当前电脑已安装项目私有 SDK 和 Gradle，可直接在 PowerShell 执行 `./build.ps1`。
- Debug APK 路径为 `app/build/outputs/apk/debug/app-debug.apk`。连接开启 USB 调试的手机后，可执行 `adb install -r app/build/outputs/apk/debug/app-debug.apk`。
- 设备测试 APK 可由 `:app:assembleDebugAndroidTest` 构建，设备在线后运行 `:app:connectedDebugAndroidTest`。
- 升级旧版时覆盖安装即可。应用包名和本机签名证书兼容旧版，Room 1→2 显式迁移旧题库、状态、来源、任务与会话。`python verify_migration.py` 可执行构建机 SQLite 迁移结构及原数据回归验证。

## 使用

1. 在题库切换通用八股或项目八股。可新建、重命名、删除自定义项目仓库，或手动录题。在设置保存个人 DeepSeek API Key，通过虚构资料测试连接。
2. 在导入页选择「导入通用八股」或「导入项目八股」。通用模式自动分类，项目模式选择/创建固定目标，AI 仅切分题答。选择 PDF/DOCX 后检查提取诊断、分块和预算，再开始解析；中断可手动恢复、重试失败块或拆分。
   - 对连续 Q 编号且可可靠区分题目/答案排版的项目 PDF，优先在本地完整提取，无需 API 请求。已有未确认项目任务可使用「重新整理编号问答（本地）」恢复原文结构，并保留手动编辑的草稿。
3. 审核题目、答案和来源，通用模式还可编辑分类。确认入库按钮固定在导入页顶部，滚动查看题目时也可直接操作。重复题干在全部通用分类或当前项目内自动保留一条、合并来源并补充缺失答案，保留已有学习状态；相似题可按需审核，各项目的同题互相独立。
4. 从全部通用题、具体通用分类或单个项目开始背诵。随机或顺序固定队列，显示答案后可标熟、跳过、撤销或恢复该范围的上次会话。
5. 在设置创建、导出或恢复 JSON v2 备份，包含两类题库及归属。兼容 v1 通用备份；恢复为全量覆盖，会先备份旧库，并清除会话与未确认导入。

## 限制与安全

- 支持有文本层的 PDF 与 DOCX 正文。OCR、老 DOC、复杂版式和自动补答案不属于第一版。
- 文件上限 50 MB、PDF 500 页、提取字符 200 万；DOCX 解压上限 100 MB。
- API Key 存在 Android Keystore 保护的 AES/GCM 密文中。仅选定块文本和分类候选发送 DeepSeek，默认模型 `deepseek-flash`、非思考、单文档预算 1 USD。单价可配置，最终账单以服务商为准。
- 导出为未加密 JSON。外部备份请自行保管。本地自动备份保留最近 7 份；卸载应用会删除应用私有数据。
- 项目是可构建开发版本。真实手机、真实 API 及模型提取质量尚待验收，完整清单在 `docs/test-matrix.md`。

## 资料与记录

- `fixtures/` 包含 50 道合成标注题、普通 PDF、双栏 PDF、DOCX、无文本 PDF、损坏 PDF；使用 `python fixtures/generate.py`（需 reportlab）重新生成。
- `docs/decisions.md` 记录架构与参数；`docs/progress.md` 记录阶段进度；`docs/import-benchmark.md` 记录待测指标；`docs/v0.2-acceptance.md` 记录 U01–U07 及 P-01–P-18 验收结果。
- `app/schemas/` 保存 Room v1/v2 schema。应用数据升级必须提供显式迁移，依赖版本和 schema 版本独立于备份格式。
- `docs/v0.2.1-pdf-regression.md` 记录真实编号问答文档发现的问题及回归验证。
