# IMate · 计算机八股文背诵 App

一款为计算机面试准备而开发的个人 Android App。导入 PDF 或 Word 资料，利用 DeepSeek 自动分类、提取题目与答案，生成可以反复背诵的本地题库，并用三种学习状态追踪复习进度。

[![IMate v0.3.0-dev](https://img.shields.io/badge/IMate-v0.3.0--dev-4F46E5)](https://github.com/cs-sdran/IMate/releases/tag/v0.3.0-dev)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84)](app/build.gradle.kts)
[![Kotlin 2.0.21](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF)](gradle/libs.versions.toml)
[![JDK 17](https://img.shields.io/badge/JDK-17-ED8B00)](app/build.gradle.kts)
[![Jetpack Compose BOM 2024.12.01](https://img.shields.io/badge/Compose%20BOM-2024.12.01-4285F4)](gradle/libs.versions.toml)
[![Room 2.6.1](https://img.shields.io/badge/Room-2.6.1-2E7D32)](gradle/libs.versions.toml)
[![Gradle 8.10.2](https://img.shields.io/badge/Gradle-8.10.2-02303A)](gradle/wrapper/gradle-wrapper.properties)

**[下载 Android APK](https://github.com/cs-sdran/IMate/releases/download/v0.3.0-dev/IMate-v0.3.0-dev.apk)** · [查看所有版本](https://github.com/cs-sdran/IMate/releases)

## 项目截图

以下截图来自 Android 模拟器，使用合成测试题目展示浅色和深色界面。

<table>
  <tr>
    <th>通用题库与学习进度</th>
    <th>独立项目题库</th>
    <th>沉浸式背诵</th>
  </tr>
  <tr>
    <td><img src="screenshots/library.png" alt="浅色通用题库、掌握率与知识分类" width="240"></td>
    <td><img src="screenshots/project-bank.png" alt="深色项目题库、独立进度与仓库菜单" width="240"></td>
    <td><img src="screenshots/study.png" alt="深色背诵界面、题目进度和展开后的答案" width="240"></td>
  </tr>
</table>

<table>
  <tr>
    <th>导入审核</th>
    <th>分组设置</th>
  </tr>
  <tr>
    <td><img src="screenshots/review.png" alt="待审核草稿、筛选与固定在顶部的入库按钮" width="240"></td>
    <td><img src="screenshots/settings.png" alt="深色外观、答案字号和背诵顺序设置" width="240"></td>
  </tr>
</table>

## 核心亮点

- **自动整理面试资料**：导入 PDF 或 DOCX，提取文本、切分问答并为通用题建议知识分类；项目题按照指定仓库集中管理。
- **人工确认后入库**：查看原文、来源和置信度提示，修正分类与答案，处理遗漏、重复或跨块题目。
- **主动回忆式刷题**：先显示题目，点击后显示答案；支持按范围随机或顺序背诵、跳过及恢复会话。
- **三状态学习管理**：未开始、正在背、已背熟。标记已背熟后自动从当前队列与后续默认队列排除，需要时可重置。
- **本地优先**：正式题库与学习记录使用 Room 持久化，可离线刷题，通过 JSON 备份迁移自己的题库。

## 功能清单

### MVP 已实现

| 模块 | 功能 |
| --- | --- |
| 资料导入 | PDF（文本型）、DOCX；本地文本提取、清理、来源锚点、分块 |
| 智能解析 | DeepSeek 通用分类切题、项目仅切题；结构明确的连续编号项目 PDF 可直接本地提取 |
| 人工审核 | 原文对照、低置信度高亮、无答案与来源异常提示、编辑分类和题答、合并、拆分、删除、手动新增 |
| 重复题处理 | 同范围完全重复题自动保留一条、合并来源，相似题提示人工核查 |
| 本地题库 | 通用知识分类、独立项目仓库、三状态统计、搜索、收藏、模糊标记、分类管理 |
| 批量操作 | 通用题批量更换分类、批量重置状态和删除；项目题在独立仓库内管理 |
| 背诵 | 随机/顺序队列、答案默认隐藏、切题动效、底部操作区、基础 Markdown 与可横向滚动的代码块 |
| 学习进度 | 已背熟题管理、单题重置、撤销最近一次标熟、恢复上一轮背诵 |
| 备份与设置 | JSON 导出与恢复、题库自动备份、API Key 本地加密存储、API 用量与费用估计 |
| 外观 | 浅色、深色、跟随系统；答案字号和默认背诵模式可配置 |

### 通用八股与项目八股

| | 通用八股 | 项目八股 |
| --- | --- | --- |
| 适用资料 | Java、MySQL、Redis、计算机网络等通用面试资料 | 针对某个个人项目的实现、架构和场景题 |
| 解析方式 | 自动切分题答并建议知识分类 | 根据用户选择的项目归档，仅提取题答 |
| 重复检测范围 | 全部通用分类 | 当前项目仓库 |
| 背诵范围 | 全部通用题或指定分类 | 指定项目仓库 |

项目仓库可独立创建、命名及管理；相同题目在不同项目中保有各自的学习进度。

### 路线图概览

下一阶段聚焦间隔重复、每日目标、复习统计与薄弱题本；TTS、Anki/Markdown 导出、OCR、标签、难度标记及可选云同步列入后续规划。[查看完整路线图](#roadmap)。

## 快速开始

### 1. 环境要求

| 环境 | 要求 |
| --- | --- |
| Android | Android 8.0（API 26）及以上 |
| IDE | Android Studio，能够同步 Android Gradle Plugin 8.7.3 |
| JDK | 17 或 21 |
| Android SDK | Android SDK Platform 35、Platform-Tools |
| Gradle | 8.10.2（使用项目自带的 Gradle Wrapper） |

在 Android Studio 的 SDK Manager 中安装所需 SDK，准备一台 Android 手机或模拟器。

### 2. 获取项目

克隆仓库到本地，并用 Android Studio 打开项目根目录。

~~~bash
git clone https://github.com/cs-sdran/IMate.git
cd IMate
~~~

首次同步 Gradle 时需要联网下载依赖。若手动配置 SDK 路径，请使用本地 `local.properties`，该文件已加入 `.gitignore`。

### 3. 构建 APK

**Windows（PowerShell）**

~~~powershell
.\gradlew.bat :app:assembleDebug
~~~

**macOS / Linux**

~~~bash
chmod +x gradlew
./gradlew :app:assembleDebug
~~~

构建成功后，APK 位于：

~~~text
app/build/outputs/apk/debug/app-debug.apk
~~~

也可以在 Android Studio 中选择已连接设备或模拟器，点击 Run 直接构建和运行。

### 4. 安装到手机

在 Android 手机开发者选项中开启 USB 调试，连接电脑并授权调试。

~~~bash
adb devices
adb install -r app/build/outputs/apk/debug/app-debug.apk
~~~

也可以将 APK 复制到手机后手动安装。升级时请使用相同应用签名和包名进行覆盖安装，并提前通过应用导出题库备份。当前已提供 Room v1 → v2 的显式迁移。

### 5. 配置 DeepSeek API Key

1. 在 [DeepSeek 开放平台](https://platform.deepseek.com/) 创建并获取自己的 API Key。
2. 打开 IMate，进入底部的 **设置** 页面。
3. 找到 **DeepSeek API** 区域，填写 API Key，点击 **加密保存**。
4. 点击 **测试连接** 确认接口可以访问。展开 **模型、预算与用量** 可设置模型 ID、单文档预算及费用估价。

当前版本默认模型为 `deepseek-flash`，模型 ID 可以在设置中修改。API Key 通过设置页保存在本地，无需写入 Kotlin 源码、Gradle 配置或 `local.properties`。

> API 解析可能产生费用，请按需配置账户与预算。手动录题、浏览题库、离线背诵以及符合本地结构提取条件的编号项目 PDF 无需调用 API。

### 6. 首次使用

准备一份可以选中、复制文字的 PDF 或 DOCX，或者使用 `fixtures/` 中的合成测试文档。

打开导入页，选择通用八股或项目八股，选取文件并检查提取诊断。解析完成后审核草稿，点击页面顶部的确认入库按钮即可生成自己的题库。也可以从题库首页直接新增一道题，体验背诵流程。

### 7. 运行测试

以 Windows PowerShell 为例：

~~~powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
~~~

连接 Android 测试设备后运行仪器测试：

~~~powershell
.\gradlew.bat :app:connectedDebugAndroidTest
~~~

使用 Python 执行 Room 数据库迁移的主机 SQLite 回归验证：

~~~bash
python verify_migration.py
~~~

当前仓库包含 JVM、MockWebServer、Room 迁移及设备端测试，可使用以上命令执行验证。

## 使用流程

~~~mermaid
flowchart LR
    A[导入 PDF / DOCX] --> B[本地提取与分块]
    B --> C[本地结构提取或 DeepSeek 解析]
    C --> D[待确认与原文审核]
    D --> E[确认入库]
    E --> F[随机或顺序背诵]
    F --> G[标记已背熟]
    G --> H[JSON 备份]
~~~

### 导入与审核

在导入页根据资料类型选择解析模式，处理完成后可以切换「低置信」「无答案」「来源异常」「跨块」和「疑似重复」筛选。根据原文修正不完整的题干、答案及分类，必要时合并、拆分或手动新增题目。

确认入库按钮固定在导入页顶部，查看长列表时仍可直接操作。题目将在确认后写入正式题库，已存在的完全重复题会自动合并来源并保留原学习状态。

### 背诵与复习

从通用全库、一个知识分类或一个项目仓库开始背诵，选择随机或顺序模式。先尝试回忆，再显示答案。已经掌握时标记「已背熟」，还需要复习时保留「正在背」，或跳过后继续背本轮的其他题目。

### 备份与迁移

在设置页创建本地备份，或主动导出 JSON 到自己选择的位置。恢复时会先显示题库、题数和来源摘要，经二次确认后全量覆盖；覆盖前会创建当前题库备份。旧版 JSON v1 与新版 v2 均可以导入当前版本。

## 刷题状态机

每道正式题目拥有一种学习状态。

~~~mermaid
stateDiagram-v2
    [*] --> NOT_STARTED
    NOT_STARTED --> LEARNING: 首次呈现题目
    LEARNING --> MASTERED: 标记已背熟
    MASTERED --> LEARNING: 撤销最近一次标熟
    LEARNING --> NOT_STARTED: 重置状态
    MASTERED --> NOT_STARTED: 重置状态
~~~

| 状态 | 解释 | 默认参加背诵 |
| --- | --- | --- |
| 未开始 `NOT_STARTED` | 题目尚未实际呈现 | 是 |
| 正在背 `LEARNING` | 已经开始学习，尚未标熟 | 是 |
| 已背熟 `MASTERED` | 已主动标记掌握 | 否 |

- 开始一轮时根据范围和状态生成固定队列，随机模式在开始新一轮时洗牌。
- 上一题、下一题和跳过沿用当前队列；切题时答案恢复隐藏。
- 标记已背熟时，从当前队列移除该题并更新学习状态。
- 已背熟题可以在题库中筛选查看、编辑或重置状态，重置后的题在下一轮重新进入背诵范围。
- 本轮题目、游标、访问记录及最近一次标熟操作持久化，支持恢复会话。

## 技术栈与架构

| 领域 | 技术选型 |
| --- | --- |
| 开发语言 | Kotlin 2.0.21 |
| UI | Jetpack Compose、Material 3 |
| 状态管理 | Android ViewModel、StateFlow、Kotlin Coroutines |
| 数据持久化 | Room 2.6.1、SQLite；DataStore 存储非敏感设置 |
| 网络请求 | OkHttp 4.12.0 |
| JSON | kotlinx.serialization |
| PDF | PdfBox-Android 2.0.27.0 |
| DOCX | ZipInputStream + XmlPullParser |
| 密钥存储 | Android Keystore + AES/GCM 加密，私有 SharedPreferences 存储密文 |
| AI 解析 | DeepSeek API，JSON Object 输出，temperature 为 0 |

项目采用按功能划分的单模块 Android 架构，手动注入依赖。Compose 界面消费 ViewModel 的状态并发送操作，由 Repository 或协调器处理领域规则、数据库事务及网络调用。

~~~mermaid
flowchart TD
    UI[Compose UI] --> VM[ViewModel / StateFlow]
    VM --> R[Repositories / Coordinators]
    R --> ROOM[Room / SQLite]
    R --> STUDY[StudyQueueReducer]
    R --> PIPE[Document Pipeline]
    PIPE --> FILE[本地文件与来源锚点]
    PIPE --> AI[DeepSeekClient / OkHttp]
    AI --> KEY[KeystoreSecretStore]
    R --> BACKUP[JSON 备份与恢复]
~~~

文档提取、AI 草稿、正式题库及学习会话各自拥有明确的数据边界。通用题与项目题使用同一套导入、审核和背诵流程，归属及查重规则由题库类型与目标 ID 控制。

## 项目结构

~~~text
IMate/
├── app/
│   ├── build.gradle.kts
│   ├── schemas/                         # Room 数据库版本结构
│   └── src/
│       ├── main/java/com/imate/recite/
│       │   ├── app/                    # 应用注入、导航、ViewModel
│       │   ├── core/
│       │   │   ├── domain/             # 领域模型与规范化规则
│       │   │   ├── data/
│       │   │   │   ├── local/          # Room、实体、DAO、迁移
│       │   │   │   ├── remote/         # DeepSeek 客户端
│       │   │   │   ├── repository/     # 题库 Repository
│       │   │   │   └── secrets/        # API Key 加密存储
│       │   │   └── ui/                 # 共用 Compose 控件
│       │   └── feature/
│       │       ├── library/            # 通用题库与项目仓库
│       │       ├── importer/           # 导入、提取、分块与进度
│       │       ├── review/             # 草稿、来源校验、确认入库
│       │       ├── study/              # 背诵队列、状态机与界面
│       │       └── settings/           # 外观、设置、备份恢复
│       ├── test/                       # JVM 与 MockWebServer 测试
│       └── androidTest/                # Room / 项目流程仪器测试
├── screenshots/                        # 真实应用界面截图
├── fixtures/                           # 合成测试资料及预期结果
├── gradle/                             # Wrapper 与版本目录
├── build.ps1                           # Windows 构建脚本
└── verify_migration.py                 # 主机 SQLite 迁移回归验证
~~~

## 数据模型

当前 Room schema 版本为 2，使用统一的题目实体存储通用题和项目题。

| 实体 | 数据职责 |
| --- | --- |
| `Category` | 题库容器，区分通用知识分类与项目仓库，名称在同类型内唯一 |
| `Question` | 题目、答案、所属题库、学习状态、收藏/模糊标记及相关时间 |
| `DocumentSource` | 源文件名称、摘要、文件类型、大小与本地暂存信息 |
| `QuestionSource` | 正式题目关联的来源位置、原文摘录、文档引用及校验状态 |
| `ImportJob` / `ImportChunk` | 导入模式、目标题库、解析快照、分块范围、处理进度和失败记录 |
| `ParseCache` | 基于文档、分块与解析配置指纹保存的可复用解析结果 |
| `ParseDraft` | 尚待审核的题干、答案、分类建议、置信度、来源和重复处理决策 |
| `StudySession` | 当前背诵范围、固定队列、游标、已看题、标熟记录及可撤销操作 |
| `ApiUsage` | API 请求尝试、模型、Token 用量、结果状态与估计费用 |

新建正式题目初始状态为未开始。确认入库时在 Room 事务内写入题目与来源，保留已有题目的学习状态。JSON 备份格式版本独立于 Room schema 版本，当前备份格式为 v2。

## DeepSeek 切题设计

### 输入流程与分块

1. 使用 Android Storage Access Framework 选择文档，并将文件暂存于应用私有目录。
2. 提取正文，清理重复页边信息，保留可追溯的页码、段落或行级锚点。
3. 如果项目 PDF 具有可靠的连续 Q 编号和独立题目排版，优先在本地直接提取完整问答。
4. 其他资料按文本边界分块，尽量在完整题目处切分，必要时使用重叠上下文。
5. 向 DeepSeek 提交待处理块的文本及锚点，由客户端校验返回结构并创建审核草稿。

通用模式提供现有知识分类候选，项目模式固定目标仓库，仅要求提取题目和答案。分类建议与置信度都可以被人工审核。

### JSON 输出

当前 API 客户端调用 `https://api.deepseek.com/chat/completions`，默认使用设置中的 `deepseek-flash` 模型，并发送以下主要参数：

~~~json
{
  "model": "deepseek-flash",
  "reasoning_effort": "none",
  "temperature": 0,
  "max_tokens": 8000,
  "stream": false,
  "response_format": { "type": "json_object" }
}
~~~

请求还包含结构化提取要求和当前分块内容。下方为通用模式的响应结构示例，题目和答案均为说明用示例：

~~~json
{
  "items": [
    {
      "category": "Java",
      "title": "HashMap 如何工作？",
      "answer": "通过哈希值定位存储位置，使用键的相等性判断处理查找和插入。",
      "confidence": 0.96,
      "warnings": [],
      "source": [
        {
          "startAnchor": "P1-S1",
          "endAnchor": "P1-S2",
          "quote": "HashMap 如何工作？"
        }
      ],
      "leftOpen": false,
      "rightOpen": false
    }
  ],
  "warnings": []
}
~~~

项目模式无需返回 `category` 字段。答案未出现时使用 `null`；置信度、来源异常和跨块提示均进入审核环节，低置信度阈值当前为 `0.7`。

### 失败重试、缓存与费用

- 客户端检查 HTTP 结果、JSON 字段、内容空白、截断与来源引文，保留失败或中断状态供用户恢复。
- 针对明确的限流及部分服务端失败进行有限重试；网络超时或取消时记录费用可能未知，允许用户主动继续。
- 解析缓存键包含文件摘要、分块文本、处理版本、导入模式及模型配置。相同配置下命中缓存可复用此前的解析结果。
- 同一道题跨块重复时，自动归并相同题干，并优先保留完整答案与来源。
- 默认单文档预算为 **1 USD**，发起请求前进行费用估计；预算不足时暂停。Token 统计、估计单价和预算可以在设置中查看或调整。

API 实际费用以 DeepSeek 服务商账单为准，应用中的估计结果用于辅助判断。

## 隐私与安全

- **API Key**：由用户在设置页填写，采用 Android Keystore 生成的密钥和 AES/GCM 加密保存；可以测试或清除密钥，备份 JSON 不包含 API Key。
- **网络数据**：调用 DeepSeek 时，相关分块正文、锚点与必要请求上下文会发送给 DeepSeek 服务；请仅导入有权处理且适合上传的资料。
- **本地数据**：Room 题库与源文档暂存于应用私有目录。Room 当前使用普通 SQLite，由 Android 应用沙盒提供访问隔离。
- **备份**：应用保留最近 7 份自动备份，并支持手动导出 JSON。导出的 JSON 文件包含题目、答案、状态、来源及必要设置，为未加密文件，请妥善保存。
- **升级与卸载**：同包名、同签名覆盖安装时使用显式数据库迁移。卸载或清除应用数据会移除本地题库，所以重要资料建议提前导出备份。

将项目托管到 GitHub 时，应遵守 `.gitignore`，避免提交 `local.properties`、API Key、签名密钥、导出的真实题库、私人 PDF/DOCX 或包含敏感内容的日志与截图。

## 已知限制

- 扫描版、图片型 PDF 首版缺少 OCR 功能，需要先转换为可复制的文本或通过外部 OCR 处理。
- Word 文件支持 `.docx`，旧 `.doc` 建议先转换为 DOCX 或 PDF。
- 多栏、复杂表格、非标准编号和特殊字体可能影响文本及来源提取，需要人工核查。
- DeepSeek 的分类、切题与置信度属于辅助建议，请在待确认页仔细核对，尤其是缺答案、来源异常与跨块内容。
- 单文件上限 50 MB；PDF 最多 500 页，提取文本以 200 万字符为限，DOCX 解压上限 100 MB。
- 自动解析依赖 DeepSeek 服务、网络、Key 余额及相应模型权限；本地题库、背诵和备份可离线使用。
- 当前为个人开发版。真机端到端测试、旧版升级及更多真实文档的解析准确性仍在持续验收中。
- 项目尚未上架应用商店，采用个人构建与安装 APK 的方式使用。暂不提供登录、支付或服务端管理功能。

## Roadmap

### 日常复习体验

- [ ] 间隔重复（Spaced Repetition）：按记忆情况安排复习时间。
- [ ] 每日背诵目标与复习计划。
- [ ] 统计看板：学习时间、完成趋势、分类掌握程度。
- [ ] 薄弱题本与错题集中复习。
- [ ] 标签、难度等级及自定义复习范围。

### 资料整理与导出

- [ ] OCR：辅助识别扫描版与图片型 PDF。
- [ ] 优化复杂版式的文档提取和来源定位。
- [ ] Anki、Markdown 格式导出。
- [ ] TTS 语音朗读与听题背诵。

### 数据与维护

- [ ] 完善真机自动化、迁移与大量题库的回归测试。
- [ ] 可选云同步及跨设备迁移方案，需要用户明确授权数据范围。

## License / 免责声明

本项目以个人学习、自用为目的，目前尚未选定正式开源许可证。源代码用于展示项目实现、学习和交流；如需复用、修改后发布或分发，请先联系项目维护者确认授权。第三方依赖遵循各自的许可证。

项目用于辅助整理面试资料与复习，AI 生成的内容可能存在错误、遗漏或分类偏差，请自行验证。API 费用、导入资料的使用权及备份文件的保管由使用者负责。

## 贡献

欢迎通过 Issue 提交使用问题、文档解析案例和改进建议；也欢迎通过 Pull Request 分享可复用的修复与改进。

如果提交解析问题，建议附上脱敏后的资料片段、应用版本、操作步骤以及预期与实际结果。请勿公开 API Key、私人题库或未经授权的项目资料。

这是业余维护的个人项目，维护节奏和响应时间会因个人安排而变化。

---

### English Summary

IMate is a personal Android app for computer science interview preparation. It converts PDF and DOCX material into reviewable question banks using local document extraction and DeepSeek, supports a three-state study workflow, and stores questions and learning progress locally with JSON backup and restore. General topics and project-specific question banks are managed independently.
