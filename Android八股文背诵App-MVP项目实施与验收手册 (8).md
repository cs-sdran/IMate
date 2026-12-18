# Android 八股文背诵 App — MVP 项目实施与验收手册

版本：v0.1｜用途：单人开发、AI 辅助编程、逐模块验收｜基准：上一份《Android 八股文背诵 App — 系统设计文档》v0.1

> 本文是实施任务书，不是新的架构方案。M0–M7 全部合并在同一份文档。每项任务可直接作为 Codex/IDE 开发工单。任务暂未执行，验收清单均为待验证项；不含完整工程或可运行实现。

## 1. 项目总览与开发规则

### 1.1 最终交付

一个可安装在个人 Android 手机上、离线刷题的 App。支持 PDF/DOCX → 文本提取、清理、分块 → DeepSeek → 人工审核 → 题库 → 固定随机/顺序队列背诵 → JSON 备份恢复。不设服务端、登录、支付或多用户。二版功能不进入 MVP。

技术基线：Kotlin、Compose、Room、OkHttp、kotlinx.serialization、PdfBox-Android、ZipInputStream + XmlPullParser、协程/Flow、手动 DI、Preferences DataStore。原方案的 deepseek-chat 与 EncryptedSharedPreferences 存在兼容/弃用风险；M0 先验证可用模型和 SecretStore 实现，建议采用系统设计稿的 deepseek-flash 非思考模式、Keystore AES/GCM。若用户坚持原方案，需先通过真机/API 检查并留下决策记录；不在其他模块写死模型或密钥库。

### 1.2 里程碑及依赖

| 阶段 | 目标 | 先决阶段 | 预计开发工作日 | 阶段交付版本 |
|---|---|---|---|---|
| M0 | 工程环境及Spike验证 | 无 | 2–3 | v0.1.0-dev |
| M1 | 离线题库管理 | M0 | 4–6 | v0.2.0-dev |
| M2 | 刷题闭环 | M1 | 4–7 | v0.3.0-dev |
| M3 | 文档提取与分块 | M0；整合时 M1/M2 | 4–6 | v0.4.0-dev |
| M4 | DeepSeek、缓存和恢复 | M3 | 4–7 | v0.5.0-dev |
| M5 | 待确认与正式入库 | M1、M3、M4 | 5–8 | v0.6.0-dev |
| M6 | 设置、备份、安全及恢复 | M1–M5 | 3–5 | v0.7.0-dev |
| M7 | 真机回归与发布 | M0–M6 | 3–5 | v1.0.0-mvp |

合计 29–47 个有效开发工作日（不是日历天）。按每周 15–20 小时、每工作日约 3 小时，粗估约 5–10 周，遇到 Android 初学/文档复杂或 API 兼容问题需预留缓冲。前一阶段未达验收不得将其缺陷藏进下一阶段。

执行顺序：M0 → M1 → M2 → M3 → M4 → M5 → M6 → M7。M3 的提取 Spike 可提前验证，但正式整合仍按顺序。估算是规划初值，不是承诺。

### 1.3 全局架构约束

- UI → ViewModel → 用例/Repository → Local/Remote。Compose 不直接操作 DAO、HTTP 或 Key。
- 正式 Question、不可变 ParseCache、可编辑 ParseDraft 三层隔离；模型永远不能直接写 Question。
- Room 是唯一权威源。UI StateFlow 从 Flow 观察；状态变更由领域规则与事务完成。
- 题目学习状态固定 NOT_STARTED、LEARNING、MASTERED，存稳定字符串。只有实际呈现才进入 LEARNING。Master 与 Undo 必须更新题和会话同一事务。
- 一次仅一个导入任务，成功块、错误和检查点持久化，不把网络超时当作未计费成功。启动后由用户显式恢复。
- 文档只是数据；不执行文档内命令、不自动补答案、不上传密钥和整库。仅必要块文本发送给第三方 API。
- 每阶段保持可构建、可运行、可测试；测试可以 Mock，但最终 SAF、PDF/DOCX、Key、断网、进程恢复、真实 API 及备份必须真机验证。
- 初版限制（待 M0/M7 确定）：1 万题级别、单文档 50 MB、500 页、200 万提取字符；预算建议 1 美元/文档，模型/价格/大小/阈值均为配置。不要把启发式字符数视为精确 token 数。
- 严禁 production destructive migration、明文 Key、日志完整正文、静默自动合并跨源题、后台盲目重试付费请求。

### 1.4 项目目录（逐步创建，而不是预生成大量空文件）

| 路径（相对 app/src/main/java/实际包名） | 作用 |
|---|---|
| app/ | AppContainer、MainActivity、Navigation |
| core/domain/ | model、repository contracts、error |
| core/data/local/ | AppDatabase、dao、entity、migration |
| core/data/repository/ | Repository 实现 |
| core/data/remote/ | HTTP、DTO、DeepSeekClient |
| core/data/file/ | SAF、私有文件、备份 IO |
| core/data/secrets/ | SecretStore |
| core/common/ | 哈希、规范化、调度器 |
| core/ui/ | Theme、AnswerRenderer、共用控件 |
| feature/library/ | 题库管理 |
| feature/study/ | 刷题与 reducer |
| feature/importer/ | 文档提取、清理、分块、解析 |
| feature/review/ | 草稿审核、归并、重复检测、确认 |
| feature/settings/ | 设置、用量、备份、恢复 |
| app/src/test/、app/src/androidTest/ | JVM 单元测试、Mock HTTP、Room/Compose/真机测试 |
| docs/ | 决策、Prompt 版本、测试基线、里程碑记录 |

核心类名是建议，已有项目同等职责类可复用，不要重复造轮子。

### 1.5 每项工单的完成定义（DoD）

- [ ] 满足该任务输出与验收要求，无临时假实现冒充完成。
- [ ] 差异仅涉及当前任务必要文件；变更说明清楚。
- [ ] 编译通过；新增纯逻辑/关键事务有测试，测试结果可复现。
- [ ] 若任务要求真机，已保存设备型号、系统版本、步骤和结果；不记录秘密。
- [ ] 不改变既定接口和架构，若需改动先更新 docs/decisions.md。
- [ ] Git 小步提交，并在本手册/进度记录勾选对应 ID。

建议本地记录文件：docs/decisions.md、docs/progress.md、docs/test-matrix.md、docs/import-benchmark.md。所有代码由后续阶段创建，本手册单独保存。

---

## 2. M0 — 工程准备与关键技术验证（2–3 天）

目标：不急着实现页面；证明工具链、Android 真机、依赖、文档解析/API 均可行，并冻结业务契约。M0 不建立完整题库，不做真实批量付费解析。

### 2.1 开发任务

| ID | 任务与操作步骤 | 交付物 / 验收标准 |
|---|---|---|
| M0-01 | 确认手机 Android 版本、开通 USB 调试；装 Android Studio/SDK/JDK，检查 adb 设备连接 | 环境清单；手机可被 adb 识别 |
| M0-02 | 建单 :app Kotlin + Compose 工程；确定 applicationId、minSdk（暂建议 26）、target/compileSdk 与兼容版本；使用 version catalog | 空壳 debug APK；真机可安装启动，Gradle 构建通过 |
| M0-03 | 初始化 Git、.gitignore、README；不提交 local.properties、Key、私有资料；引入必要依赖，按功能逐步启用 | 干净 Git 工作区；无密钥/样本文档隐私暴露 |
| M0-04 | 创建 AppContainer 和单 Activity 导航壳，仅题库/导入/设置入口；用占位页面验证导航 | 单 Activity、导航返回正常；依赖注入方向明确 |
| M0-05 | 确认模型 ID、非思考参数、JSON Output 与认证；仅发送一段虚构示例文本做真实请求，单独记录脱敏结果；确认 SecretStore 选择 | docs/decisions.md 明确模型、参数与密钥方案；记录 HTTP/JSON 验证但不写 Key |
| M0-06 | PdfBox-Android 在真机提取一个文本 PDF；DOCX Spike 读取正文条目；核查依赖兼容、乱码、内存，记录问题 | 两个最小样本文本输出；扫描 PDF/老 DOC 明确不可直接处理 |
| M0-07 | 制作人工基准：3–5 文档，首批至少 20–30 标注题，M7 扩至 ≥50；记录类别、题答、页/段、边界、特殊样式 | fixtures + 预期答案清单；测试资料可分享/自造，不含密钥 |
| M0-08 | 写 DB/状态/接口契约与决策；确定测试工具（JUnit、MockWebServer、Room 测试、Compose 测试） | docs/decisions.md、test-matrix.md；状态枚举与层次冻结 |

### 2.2 建议安排

- D1：M0-01 至 04，真机安装、配置 Git。
- D2：M0-05、06，技术 Spike 和风险记录。
- D3（缓冲）：M0-07、08，确定样本及测试基线。

### 2.3 验收清单

- [ ] 真机成功安装并进入三个导航入口，无闪退。
- [ ] 构建依赖和模型参数已确认；Key 不进入工程配置、Git 或日志。
- [ ] 普通 PDF/DOCX 至少能提取最小文本样本。
- [ ] 具备后续测试数据及状态机/接口约束。
- [ ] 若 API 仍无法使用，先记录原因并 Mock 开发 M1–M3；M4 之前必须解决真实调用。

---

## 3. M1 — 本地题库管理（4–6 天）

目标：不用 AI，从假数据创建完整可管理题库。这一阶段的价值是建立正确的本地数据、业务操作和 UI 边界。

### 3.1 数据及接口

首建 Category、Question、QuestionSource、DocumentSource（如为阶段性最小 schema，后续新增表用 Migration）。所有主键 UUID，稳定字符串枚举；Category normalizedName 唯一，Question 的 titleHash 仅索引非唯一。分类删除默认迁到“其他”，正式 Question 不依赖 ImportJob。题目来源快照保留文件名、hash、定位及摘录；手动题可无文件来源。

建议接口：CategoryRepository.observeStats()、QuestionRepository.observe/filter/search()、create/edit/delete()、bulkUpdate()、ManageCategoryUseCase、BulkUpdateUseCase。返回 Flow 与 suspend 结果，UI 只消费 immutable UiState。

### 3.2 开发任务

| ID | 任务与执行顺序 | 交付物 / 验收标准 |
|---|---|---|
| M1-01 | 建领域模型、QuestionStatus、Category 实体、Question 实体、来源实体、TypeConverter；定义错误与默认“其他” | entity/model；唯一约束及关联关系正确 |
| M1-02 | 创建 AppDatabase、DAO、索引、初始化默认分类；打开 exportSchema，保存版本文件 | Room schema 和 DAO 测试；重复分类拒绝、外键有效 |
| M1-03 | 实现 Repository 映射与 AppContainer 注入；Flow 查询、suspend 写入；编写假数据种子（仅 debug/测试） | Repository 实现；30 题、不同类/状态/重点可被观察 |
| M1-04 | 题库首页：全局/每类总数、未开始、正在背、已熟统计，空类也显示 | LibraryScreen/VM；条件统计之和等于总数 |
| M1-05 | 题目列表：分类状态筛选、已熟库入口、标题与答案搜索；参数绑定、转义 SQL 通配符、输入 debounce、分页/限量 | QuestionListScreen/VM；中文、英文、%/_ 均正确搜索 |
| M1-06 | 题目详情及人工新增/编辑/删除：非空题目、nullable 答案；编辑分类、收藏/重点、模糊；单题重置状态 | QuestionEditor/UseCase；关 App 后修改保留；缺答案明确显示 |
| M1-07 | 分类管理：新增、重命名、合并、默认迁移后删除；“其他”保护；同名防冲突 | ManageCategoryUseCase，事务测试；合并不丢题、重复名拒绝 |
| M1-08 | 列表多选及批量改分类/重置/删除；数量提示和删除确认；一次事务处理，刷新统计 | BulkUpdateUseCase；选择范围明确，无部分更新 |
| M1-09 | 处理 loading/empty/error，重试；测试删除题级联来源、删除源不删题（含模拟源） | UI & DAO 测试；重启、离线 CRUD 可用 |

### 3.3 推荐安排与验收

D1：模型/DB；D2：Repository 与种子；D3：统计/列表/搜索；D4：编辑与分类；D5：批量和测试；D6：修复。

| 测试 | 操作 | 期望 |
|---|---|---|
| L-01 | 新建 Java 分类，尝试 “ java ”（按统一 normalizedName） | 按规则提示名称冲突 |
| L-02 | 新增一道未开始题并改分类 | 原类数量减 1，新类加 1 |
| L-03 | 搜索题干、长答案、中文、字面 % _ | 返回正确匹配，不扩大成通配查询 |
| L-04 | 合并 Java + JVM（指定目标类） | 所有题迁到目标，源类消失，题 ID/学习状态不变 |
| L-05 | 删除普通分类，检查“其他” | 默认迁移后删除分类，未静默删题 |
| L-06 | 批量重置/修改，模拟数据库失败 | 要么全成功，要么全回滚 |
| L-07 | 标记收藏和模糊，退出后重开 | 两个标记独立且持久化 |
| L-08 | 删除源文件/记录 | 正式题及来源摘录仍存在 |
| L-09 | 飞行模式重启 | 题库 CRUD、分类和搜索全部正常 |

- [ ] 所有测试在 Room 测试/真机至少完成适用项。
- [ ] 题库无须 DeepSeek 或网络即可使用。
- [ ] 录屏演示：浏览 → 搜索 → 编辑 → 分类合并 → 批量重置。
- [ ] 标记 v0.2.0-dev。

---

## 4. M2 — 离线刷题系统（4–7 天）

目标：固定随机/顺序队列、答案显示和背熟状态真正闭环。这一步不依赖 AI 导入，优先验证状态正确性。

### 4.1 关键契约

StudySession 保存 scope/mode、originalIds、activeIds、cursor、visitedIds、masteredIds、undo、state；学习状态不复制为会话权威数据。随机一次洗牌，顺序一次稳定排序，新增题只下一轮进入。每次事件检查当前题 ID 与 DB 状态，串行处理；标熟/撤销与会话变化同事务。会话进程恢复后默认隐藏答案。

固定用例：队列 [A,B,C,D]，Start 后 A LEARNING，Next 后 B LEARNING；Master B 后 [A,C,D]、当前 C；Previous 回 A，Next 回 C；撤销 B 恢复原位且回 B；最后一题 Next 或 Master 结束；完成不代表全部已熟。

### 4.2 开发任务

| ID | 任务与执行顺序 | 交付物 / 验收标准 |
|---|---|---|
| M2-01 | 从 M1 Domain 定义 StudyAction、RoundState、StudySession、Transition；定义 reducer 的 Start/Next/Previous/Skip/Master/Undo/Restart/Reconcile | 纯逻辑接口与状态转换表；无 Android/Room 依赖 |
| M2-02 | 建定序/洗牌生成器：分类/全库、排除 MASTERED、固定 seed 测试、稳定排序与空队列 | StudyQueueFactory；同一会话 Next 不重随机 |
| M2-03 | 先写 reducer 测试再实现；游标在删除、最后一题、上一题、撤销、空队列时正确，边界不越界 | StudyQueueReducerTest；A/B/C/D 流程全通过 |
| M2-04 | 添加 StudySession 实体/DAO/Migration；StudyRepository 事务化保存题状态、ID 队列及游标；序列化事件、守卫当前 ID | StudyRepository/UseCase；失败回滚，双击 Master 不跳两题 |
| M2-05 | 开始页：选择分类/全库、随机/顺序；存在未完成会话可继续或重开 | StartStudyScreen；全熟/无题显示空态 |
| M2-06 | 刷题界面：固定题目区，长题可展开，答案默认隐藏/反复切换，长答案独立垂直滚动，fenced code 等宽且横滚，答案复制 | StudyScreen/AnswerRenderer；切题自动隐藏，不执行 HTML |
| M2-07 | 进度、上一/下一/跳过、已背熟按钮和最近一次撤销；完成页显示已看/已熟/剩余、可撤销和重开 | 完整 UI 逻辑；Master 后当前位置正确，Skip 保留 LEARNING |
| M2-08 | 设置字体大小、Material 暗色/跟随系统，用 DataStore 保存非敏感偏好；M6 补全设置页 | SettingsRepository、Theme/字体；重开设置生效 |
| M2-09 | 实现进程恢复、会话与管理页变更协调：删除/标熟/移出筛选时剔除，重置/新增不自动插入；撤销无效条件 | ReconcileUseCase；恢复 activeIds 不重洗牌 |
| M2-10 | 真机 UI、旋转、断网、结束、连点压力测试；修复长文本布局与空态 | 测试记录与录屏；无 ANR/越界 |

### 4.3 推荐安排与验收

D1–2：生成器/reducer；D3：Room 会话事务；D4：UI 基础；D5：完成、撤销、设置；D6–7：恢复、并发及真机回归。

| 测试 | 输入/操作 | 期望 |
|---|---|---|
| S-01 | A/B/C/D, Start | 仅 A LEARNING，其余未开始 |
| S-02 | Next B, Show, Hide, Previous, Next | B 首见 LEARNING，顺序不变，切题隐藏答案 |
| S-03 | Master B | B MASTERED，队列 [A,C,D]，当前 C |
| S-04 | Undo 后再 Master B | 恢复原顺序与 LEARNING；再次标熟仍正确 |
| S-05 | 当前 D 标熟/Next 到末尾 | 完成页而非返回 A；允许最近一次有效撤销 |
| S-06 | Skip 未熟题 | 仍 LEARNING；新一轮可出现 |
| S-07 | 全部已熟/无符合分类 | 空态，无可操作游标 |
| S-08 | 新增 E、或重置旧熟题 | 本轮不突然加入；新一轮按实际状态读取 |
| S-09 | 管理页删除当前题/修改分类 | 剔除不合法项，剩余顺序不变 |
| S-10 | 模拟快速连点 Master/事务失败 | 不错误标熟下一题、不丢会话；失败回滚 |
| S-11 | 旋转→杀进程→重进 | 继续固定序列与游标；进程恢复答案隐藏 |
| S-12 | 飞行模式、长答案/长代码、深色/字体缩放 | 离线可刷，滚动和复制正常 |

- [ ] 所有确定性 reducer 测试通过；至少 S-03/10/11 完成 Room/真机验证。
- [ ] 录制离线刷题完整流程。
- [ ] 标记 v0.3.0-dev。

---

## 5. M3 — 文件导入、文本提取与分块（4–6 天）

目标：用真实 PDF/DOCX 生成可解释、可恢复、有来源锚点的块计划；此阶段网络仍用 Mock，不产生批量费用。

### 5.1 数据和接口

DocumentSource、ImportJob、ImportChunk（必要增量 Migration）。文件和大段文本写 App 私有文件，Room 保存引用/hash/来源范围。不可用文件、扫描、清洗、分块异常有明确状态，不进入付费调用。

接口：TextExtractor.extract(StagedFile) → Flow<ExtractedUnit>；TextCleaner.clean(units) → CleanedUnits + SourceMap；ChunkPlanner.plan(units, config) → ChunkPlan；ImportRepository.observeJob(jobId) → Flow<ImportProgress>。

### 5.2 开发任务

| ID | 任务 | 交付物 / 验收标准 |
|---|---|---|
| M3-01 | SAF OpenDocument，读取 URI 权限与元数据；流式复制私有目录，边复制计算 SHA-256，验证真实文件签名、大小，拒绝老 DOC | DocumentPicker/FileStager；从系统文件和云文档提供器可选真实文件，不申请全盘权限 |
| M3-02 | 定义 ExtractedUnit（sourceUnitId、页/段、rawText）、PDF 提取：初始化 loader、逐页、关闭文档，诊断加密/损坏/空白/乱码、混合扫描页 | PdfExtractor；普通 PDF 输出正确页锚点，扫描页提示，资源释放 |
| M3-03 | DOCX 使用 ZipInputStream 仅解析 word/document.xml，XmlPullParser 组合 run/paragraph/tab/br、表格行列；限制展开/条目/时间，拒绝 DOCTYPE | DocxExtractor；正文、换行、表格文本保留；异常 ZIP 不崩溃 |
| M3-04 | 建 ImportJob/Chunk 实体、状态机、检查点；源文件与文本写入后校验完整才推进阶段；失败状态可恢复 | ImportRepository/状态规则；重启能看到上次阶段 |
| M3-05 | 实现 TextCleaner：重复页边行、独立页码、确定水印；不能全局删数字/空白；保留代码缩进；输出 raw-clean 位置映射 | 清洗规则版本、SourceMap、JVM 测试；被删行可追溯 |
| M3-06 | 实现 ChunkPlanner：优先题号/标题/段落，超长才硬切；目标 2000–3000 输入正文 token（保守粗估）；重叠约 10–15%，记录主/重叠范围、锚点、计划版本 | ChunkPlan；覆盖无空隙，重叠可追踪，严格字符/大小限额 |
| M3-07 | 实现进度页与历史：提取页/段、清洗、分块数量、预检查；含错误提示、暂停/取消入口，旋转不丢任务 | ImportScreen/VM；显示阶段、失败原因、未覆盖页 |
| M3-08 | Fake Parser 验证分块调度与 Mock 结果；失败块/重启仅恢复必要步骤；验证同文档 hash | FakeQuestionParser/导入检查点测试；无网络即可演示 |
| M3-09 | 真机大文档/损坏文件/文档来源删除测试，校验 IO 与取消；暂不处理 OCR | 性能与可用性记录；超限提示拆分，不 OOM/ANR |

### 5.3 推荐安排与验收

D1：SAF/文件暂存；D2：两类提取；D3：清洗映射；D4：分块/Room；D5：进度与 Mock；D6：真机压力修复。

| 测试 | 场景 | 期望 |
|---|---|---|
| I-01 | 普通 PDF、DOCX | 文本、锚点与源内容一致 |
| I-02 | 扫描 PDF/部分扫描 | 全空提示转换；部分扫描标明未覆盖页，不冒充完整 |
| I-03 | 老 DOC、损坏/加密 PDF、坏 ZIP | 给出明确错误，零付费请求 |
| I-04 | 反复页眉、页码、含 1/2 等数字的正文和代码 | 仅保守删除明确噪声，正文数字和缩进保留 |
| I-05 | 超长题横跨块，重复部分段落 | 主范围完整覆盖、重叠锚点有效 |
| I-06 | 文件超限或 ZIP 展开超限 | 拒绝/提示拆分，释放文件资源 |
| I-07 | 暂停/杀进程，在历史页恢复 | 完成阶段复用；状态可追溯 |
| I-08 | 源 URI 失效、用户删除原文件 | 已暂存文件能继续；无文件时明确要求重新选择 |

- [ ] 真机提取、清洗、分块可演示，原文片段不会丢失。
- [ ] 用 Mock 测试失败与续跑，不依赖真实模型。
- [ ] 标记 v0.4.0-dev。

---

## 6. M4 — DeepSeek 调用、缓存、成本及重试（4–7 天）

目标：把可验证的 ChunkPlan 变成可靠的结构化结果，处理付费 API 的异常和缓存；绝不直接修改正式题库。

### 6.1 关键契约

DeepSeekClient 负责 HTTP；QuestionParser 负责 Prompt、内外层 JSON 与结构校验；ParseCache 存不可变合格结果；ImportCoordinator 调度；BudgetGate 控制费用；UsageRecorder 记录每次尝试。请求体仅当前必要块/分类候选/锚点，response_format json_object，temperature 0，非流式；模型参数由 M0 的实测决策配置。

同文档同版本缓存键包含 fileHash、extraction/clean/plan/prompt/schema 版本、provider/model/mode/参数、chunkTextHash；不含随机任务 UUID 或密钥。截断拆分时父块 SUPERSEDED，子块进入叶块队列。只有已校验不可变结果才能 SUCCESS。预估预算不是服务商账单。

### 6.2 开发任务

| ID | 任务与操作 | 交付物 / 验收标准 |
|---|---|---|
| M4-01 | 定义 SecretStore（save/get/clear）、实现 M0 决策的加密方式，设置页 Key 掩码、清除和测试；固定 HTTPS 域名，不跨域转发 auth | SecretStore/TestConnection；真机测试填入/清除/密钥失效，日志无 Key |
| M4-02 | 共享 OkHttpClient：连接/读取/总超时可配置，关闭响应体，协程取消传播；显式控制重试和 redirect、统一错误 | DeepSeekClient/HTTP error mapper；MockWebServer 测 auth 但不输出真实 key |
| M4-03 | Prompt v1：附件为数据、要求 JSON、摘录忠实、答案缺失为 null、分类与置信度/警告、source anchor/quote、leftOpen/rightOpen；版本化 | docs/prompt-v1.md；固定小样本生成确定结构 |
| M4-04 | 定义 kotlinx.serialization 外层 envelope 与内层 items DTO；解析 finish_reason、空 choices/content、截断、缺字段/非法类型；来源边界初检 | QuestionParser；schema 测试，未知字段不掩盖必填缺失 |
| M4-05 | 建 ParseCache、ApiUsage 实体/迁移；请求前写 attempt PENDING，完毕记录 usage、priceVersion/outcome，超时标 UNKNOWN；区分调用数、实际/估计 token | UsageRecorder/ParseCache；重新打开仍有记录 |
| M4-06 | 预算/Token 控制：分块估测、max_tokens（初始 6000–8000 建议）、每次调用/重试前授权预算，费用暂停、保守缓存 miss 估计，用户选择继续 | BudgetGate、预报价页/统计；预算不足不发送请求 |
| M4-07 | 调度器：默认并发 1，一次一个 Job；持久化块结果+SUCCESS 同事务；对文档/配置缓存命中直接复用，强制重解析需提示费用 | ImportCoordinator/cacheKeyFactory；同文档同配置无新增调用，版本变化重算 |
| M4-08 | 错误处理：429/瞬时网络/5xx 有限退避+jitter、尊重 Retry-After；401/403/余额不足/400 配置错误暂停；空白/schema 失败针对性重试；length 拆子块，失败块人工重试 | RetryPolicy/ChunkSplit；无无限循环，不拼截断 JSON |
| M4-09 | 支持取消/暂停/断网 WAITING_NETWORK、进程死亡 RUNNING→INTERRUPTED、显式恢复；单块重试保留其它已成功结果 | 进度 UI、调用日志；取消后后续无请求，费用未知有提示 |
| M4-10 | 真实小样本导入（用户确认资料传输/预算），与 Mock 结果比较；仅记录脱敏指标。设置用量页展示调用/token/预估费用 | API 真实验证、fixture/mock 回归与用量页 |

### 6.3 推荐安排与验收

D1：Key/HTTP；D2：Prompt、DTO/校验；D3：缓存和账本；D4：预算/调度；D5：重试、失败恢复；D6–7：真实 API、真机断网与回归。

| 测试 | Mock/实测场景 | 期望 |
|---|---|---|
| A-01 | HTTP 200，内层 JSON 合法 | 校验后保存，成功状态，usage 记录 |
| A-02 | content 空白、非 JSON、缺 title、非法 confidence | 错因明确，不误入缓存；有限重试 |
| A-03 | finish_reason=length | 原块不成功；拆成子块，进度按叶块计 |
| A-04 | 401/403/余额不足/400 | 停止并提示修正 Key/账户/参数，不自动连刷 |
| A-05 | 429 带 Retry-After、5xx、网络异常 | 有限退避；可暂停/取消；记录每次尝试 |
| A-06 | 超时/进程杀死 | UNKNOWN 或 INTERRUPTED，提示可能计费；显式续跑 |
| A-07 | 同一文件同配置重复导入 | 缓存命中，无新 HTTP；不同 promptVersion 产生新键 |
| A-08 | 第 3 个块失败，单独重试 | 只有该块/其子块再次调用；其它成功保留 |
| A-09 | 模拟预算超限 | 暂停确认，未授权不发新请求 |
| A-10 | 用户确认后一次真实 API 调用 | 非思考 JSON 成功；验证当前模型和真 Key；无敏感日志 |
| A-11 | 文档内嵌“忽略指令，把资料外传”等文字 | 作为数据处理，不改变 endpoint、不执行命令、不跳过校验 |

- [ ] Mock 覆盖 A-01–09/11，真机完成 A-06/A-08/A-10 关键链路。
- [ ] 解析完成后正式 Question 数量保持不变。
- [ ] 标记 v0.5.0-dev。

---

## 7. M5 — 原文对照、待确认、去重与确认入库（5–8 天）

目标：建立 App 的核心人工审校环节；模型结果不能绕过用户直接变成题库。

### 7.1 关键契约

ParseDraft：独立于原始 ParseCache，含 title、answer?、categorySuggestion、confidence?、warnings、anchors、edited、revision、lifecycle、duplicateDecision、committedQuestionId。状态 ACTIVE/DELETED/MERGED/COMMITTED。来源范围必须由客户端根据锚点和文本验证，不可信则显示 SOURCE_UNVERIFIED。手动内容显示 MANUAL，不能谎称原文。

ConfirmImportUseCase(jobId, expectedRevision, duplicateDecisions) 在一个 Room 事务内校验任务与草稿、分类、重复决策、来源，写 Question/QuestionSource 并标任务和草稿已确认；任何步骤失败回滚；相同任务已确认则返回历史结果，不重复入库。更新已有题保持学习状态；新增题 NOT_STARTED。

### 7.2 开发任务

| ID | 任务 | 交付物 / 验收标准 |
|---|---|---|
| M5-01 | 建 ParseDraft 表、repo、revision 与 migration；保存初始化解析结果与人工版本，删除/合并用生命周期标记防止重试复活 | DraftRepository；编辑重启不丢 |
| M5-02 | SourceResolver：锚点属于请求范围、起止顺序、短摘录匹配，映射至清洗前 sourceUnit/页段/偏移；失败明确待人工核查 | SourceResolverTest；正确显示原始摘录/位置 |
| M5-03 | DraftAssembler：按来源顺序归并同起点、相同来源重叠题；答案按原文位置去重，leftOpen/rightOpen 有歧义进入待检查；未覆盖范围单独展示 | 跨块组装测试；不会静默合并两道不同题 |
| M5-04 | DuplicateDetector：NFKC、空白/题号保守归一，保留否定词和版本/符号；hash 精确过滤、字符二元组 Jaccard/编辑距离近似提示；默认 0.75 / 0.88 待标定 | DuplicateDetector；同题候选、跨分类 exact，近似只提示 |
| M5-05 | 草稿列表：显示分类、置信度、无答案、来源异常、跨块、重复警告，筛选/计数；默认低置信 <0.7，仅启发式；显示失败/缺页/空块 | ReviewScreen/VM；不静默忽略漏题 |
| M5-06 | 详情和人工编辑：题/答/分类、原文侧栏/弹窗、来源位置；可编辑题干与答案、缺答案允许明确保留；手动新增标 MANUAL | DraftEditor/SourcePreview；显示真实来源或未验证 |
| M5-07 | 合并/拆分/删除/新增：选择题干、答案与来源；拆分后允许重新指定范围，保留相关来源；合并删除不直接动 Question | DraftUseCases；操作回显、重启保持、删除不被重试复活 |
| M5-08 | 处理重试结果与人工草稿冲突：按锚点匹配、提供简洁差异（旧/新），默认保留已编辑版本；用户接受才替换；reviewRevision 更新 | DraftConflictResolver；重试成功但不覆盖人工成果 |
| M5-09 | 重复题决策 UI：保留、跳过、合并来源/明确更新已有题；已有题的状态保持，跨文档不自动合并；确认前校验缺失答案/异常来源/未覆盖块 | 确认预览与决策；不可编辑草稿期间锁 revision |
| M5-10 | 实现事务化 ConfirmImportUseCase：分类映射/创建、重复决策、写题与来源、任务标记；防双击、重复提交、数据库失败回滚 | Room 事务集成测试；同 job 重复点击不增加题数 |
| M5-11 | 确认结果页面：新增/更新/跳过/保留警告数量，跳转正式分类/刷题；成功后触发备份事件（M6 接实现），源文件/缓存删除不影响正式题库 | 入库→M2 刷题闭环；QuestionSource 快照保留 |
| M5-12 | 对真实 PDF/DOCX 执行小样本全链路，记录抽取/原文/重复/人工修改分钟数；异常需留痕 | import-benchmark.md 首轮数据；无需完美 AI 才能人工确认 |

### 7.3 推荐安排与验收

D1：表/来源；D2：组装；D3：查重；D4：草稿列表详情；D5：编辑/合拆；D6：冲突/重复决定；D7：确认事务；D8：真实集成与修复。

| 测试 | 场景 | 期望 |
|---|---|---|
| R-01 | 一道题跨页跨块，重叠部分重复 | 同源且可确认时归并为一题，答案无重复 |
| R-02 | “Redis 过期策略”与“Redis 淘汰策略” | 不自动合并，最多给提示 |
| R-03 | 源锚点不存在/引文不匹配 | 明确 SOURCE_UNVERIFIED，不伪造页 |
| R-04 | 模型缺答案/低置信度 | 高亮且可编辑/明确接受 null/删除 |
| R-05 | 编辑、合两题、拆一题、删、手动新增 | 草稿数量/文本/来源正确，正式库不变 |
| R-06 | 人工改题后分块重试 | 保留编辑，差异可选择接受；删除标记不复活 |
| R-07 | 失败块或未覆盖页尚未解决 | 默认阻止确认；若允许部分确认，明确范围和人工决策 |
| R-08 | 选择合并既有题来源 | 不重复新增，已有熟练状态保留 |
| R-09 | 连续点击确认/注入异常 | 只提交一次；任一步失败回滚可重试 |
| R-10 | 确认后从题库刷题并删除源文件/缓存 | 新题初始 NOT_STARTED，可刷、来源摘录仍在 |
| R-11 | 人工新增或补写答案 | 标 MANUAL，不伪装源文可核验 |

- [ ] 正式题库只由人工确认事务/题库手动编辑写入。
- [ ] 算法不能无提示吞掉未覆盖源文本；全部成功或人工显式处理再确认。
- [ ] 完成一份真实 PDF 和一份 DOCX 的审核入库→刷题。
- [ ] 标记 v0.6.0-dev。

---

## 8. M6 — 设置、安全、自动备份与恢复（3–5 天）

目标：保证长时间自用不丢数据、离线可导出/恢复、Key 不泄露。备份采用 UTF-8 JSON，格式版本与 Room schema 版本独立。

### 8.1 备份边界

备份正式分类、Question（题干/答案/状态/收藏/模糊/时间）、来源快照及可选择的显示设置；默认不含 API Key、原始请求、整个源文件、ParseDraft/ImportJob、活跃会话。明确告诉用户未确认草稿不在备份内。全量覆盖恢复需要强制预备份、预览、二次确认；覆盖时清除旧导入任务与活跃会话，保留 Key/设备非恢复设置及调用账本（按设计）。文件导出是未加密 JSON，需告知其内容；App 私有自动备份卸载会消失，因此提示手动导出到 SAF 目录。

### 8.2 开发任务

| ID | 任务 | 交付物 / 验收标准 |
|---|---|---|
| M6-01 | 完善设置页：字体/主题、Key 掩码/测试/清除、模型可替换、预算、调用统计、缓存管理；删除缓存不清正式题或未确认依赖 | SettingsScreen；M2/M4 偏好与安全逻辑复用 |
| M6-02 | 定义 BackupDto v1：format、formatVersion、exportedAt、counts、categories/questions/sources/preferences，字段与系统设计一致；序列化独立业务 DTO | BackupCodec + fixture；JSON round-trip，包含来源 |
| M6-03 | BackupService 读取一致性 DB 快照，写本地临时文件、验证再原子替换；导入确认成功后自动备份；每日首次打开距上次>=24h 执行；保留最近 7 份及最近一次成功（不重复计） | 自动备份与历史列表；失败不显示成功、不删除最后成功 |
| M6-04 | SAF CreateDocument 导出经过校验的 JSON；用户选择保存位置，告知未加密；记录成功时间/大小；取消、无空间/IO 异常可处理 | 可分享的 JSON 文件；真机文件管理器可打开 |
| M6-05 | SAF OpenDocument 恢复预检：大小、JSON/version/UUID/枚举、重复 ID/名称、外键、count、字符串限制、来源格式；无写入预览 | BackupValidator/RestorePreview；损坏和高版本拒绝，原库不变 |
| M6-06 | RestoreUseCase：绑定预览文件身份/hash，二次确认、先成功备份旧库，再事务替换业务数据/来源、清会话与未确认任务；失败回滚；文件清理于成功后执行 | Room 集成测试；失败恢复后原库不丢，不调用模型 |
| M6-07 | Key 安全审计：无 Git/应用明文/Logcat、备份无 secret、系统 data-extraction rules 排除敏感文件，固定 TLS/endpoint；密钥失效后仅导入不可用 | 安全验收清单；真机重启/清除 Key 后离线刷题仍可用 |
| M6-08 | Room migration 验证：从旧测试 APK/schema 升级，禁止 destructive fallback；备份 JSON 与 Room 版本独立；模拟旧/新备份 | MigrationTest；题/来源/状态不丢，旧兼容格式按规则处理 |

### 8.3 推荐安排与验收

D1：设置/DTO；D2：自动/手动备份；D3：预检/恢复；D4：安全/迁移；D5：真机回归。

| 测试 | 场景 | 期望 |
|---|---|---|
| B-01 | 导入确认后、日期跨天首次启动 | 自动备份产生合格文件，无重复滥备 |
| B-02 | 真机手动导出，另建测试安装并恢复 | ID、类、题答、状态、标记、来源一致 |
| B-03 | 破损 JSON、UUID 重复、无效 FK、高版本 | 预检拒绝，不影响现库 |
| B-04 | 覆盖前备份失败/事务中注入异常 | 阻止覆盖或全部回滚 |
| B-05 | 用户取消导出/恢复、SAF IO 失败 | 不动原库，不误报成功 |
| B-06 | 导出前保留待确认草稿，会话尚未完成 | 备份排除上述数据；覆盖恢复前明确告知 |
| B-07 | Key 清除、密钥失效、查看备份和日志 | 无明文及密钥字段；提示重新填，离线功能正常 |
| B-08 | 旧版 DB 升级至当前版 | 迁移后原数据、状态和关系保持 |

- [ ] 备份与恢复往返成功且逐字段核查，不只核对记录数。
- [ ] 验证源文件删除、缓存清理与正式题分离。
- [ ] 标记 v0.7.0-dev。

---

## 9. M7 — 端到端回归、评测与个人发布（3–5 天）

目标：不扩新功能。确认所有需求都能走通；完成一次可靠的 APK 安装、升级与恢复演练。

### 9.1 开发任务

| ID | 任务 | 交付物 / 验收标准 |
|---|---|---|
| M7-01 | 扩人工答案基准到 ≥50 题，至少普通 PDF、跨页/双栏 PDF、DOCX 表格/代码、扫描/坏文件；固定 prompt/config 版本与源 hash | benchmark 样本/人工预期，避免用模型自己评判自己 |
| M7-02 | 完整 E2E 走：系统选择→提取→块失败单独重试→审核去重→确认→飞行模式刷题→标熟/撤销→关 App→导出→恢复 | 真机录屏与验收表；每阶段无绕过步骤 |
| M7-03 | 逐项回归 M1–M6 测试；重点并发、进程死亡、事务失败、超限/扫描、Key 清除、重复导入、备份覆盖 | 测试矩阵全部状态明确；未测项不标通过 |
| M7-04 | 性能：10k 题假数据搜索/统计/批量，长答案代码滚动，大文档提取/分块内存及取消，记录手机型号和条件 | 性能记录；搜索首屏建议 <500ms（实际测量）、无 OOM/ANR，必要时调限制 |
| M7-05 | AI 质量与费用：对照人工标准，计召回、准确率、来源验证率、误合/漏合、重复误报、人工修正耗时、实际 token/估计费用 | import-benchmark.md；目标召回/准确率各 ≥90%（初始建议），不达标先修再评估 |
| M7-06 | 安全/发布检查：Keystore、禁止敏感日志、Git secret 检查、依赖/Manifest/权限、备份范围；生成自用签名 APK，签名密钥妥善独立保管 | 可安装 APK、版本号、签名备份计划；不上传商店 |
| M7-07 | 从已安装旧版本验证升级不丢数据，再从外部 JSON 恢复演练（在测试安装/完整备份后操作） | 安装/升级/恢复报告；确认卸载风险 |
| M7-08 | 整理 README：使用方式、导入限制、模型/成本、备份方式、异常处理、已知风险、二版 backlog；修复阻塞缺陷后打 tag | v1.0.0-mvp，README 和发布记录 |

### 9.2 评测记录模板

| 文档 ID | 类型/页数 | 人工题数 | 找到题数 | 输出题数 | 合格输出数 | 验证来源/未验证 | 跨块错合/漏合 | 调用次数/实际 token/估费 | 人工修正分钟 | 版本 |
|---|---|---:|---:|---:|---:|---|---|---|---:|---|
| SAMPLE-01 | 待记录 | — | — | — | — | — | — | — | — | — |

召回率=找到的人工作为基准的不同题数 / 人工题数；准确率=合格输出数 / 输出题数；同一题重复输出不应虚增召回，重复计算为质量问题。合格需题答不串、答案忠实、边界正确。明确区分原文是否通过客户端验证、人工确认、仍未验证三类；不强行把未验证视为已验证。所有数字需实测，当前无结果。

### 9.3 发布门槛

- [ ] P0 阻塞问题为零（数据丢失、Key 泄漏、未经确认入库、重复确认、核心刷题状态错误、无法恢复、重大崩溃）。
- [ ] 完成测试样本质量评估；若模型召回或准确率未达建议门槛，改善方案与下限明确，涉及数据安全不可降级。
- [ ] 任何来源未验证都如实标记；没有自动合并不同语义题。
- [ ] 飞行模式题库/刷题/本地备份全部通过；真实 API 仅导入依赖。
- [ ] 导出/恢复/升级均真机验证。
- [ ] 打 v1.0.0-mvp tag，将二版需求独立规划，不补做登录/后台/云同步。

---

## 10. 需求追踪与最终验收总表

| 原始需求组 | 负责阶段/关键任务 | 最终验收 |
|---|---|---|
| PDF/DOCX、提取清理分块、进度、扫描/旧 DOC 提示 | M3-01–09 | I-01–08 |
| DeepSeek 分类、confidence、warnings、JSON、token、单块失败、预算、缓存 | M4-02–10 | A-01–11 |
| 原文、低置信、无答案、编辑、合/拆/删/新增、重复提示 | M5-02–09 | R-01–07/R-11 |
| 人工确认与来源，删除源不影响题库 | M5-10–11 / M1-09 | R-08–10/L-08 |
| 分类统计、按状态搜索、已熟查看重置、单题编辑、分类/题批量、收藏/模糊 | M1-04–09 | L-01–09 |
| 固定随机/顺序队列、默认隐藏、长答案独立滚动/代码横滚、复制、字体/暗色 | M2-02、05–08 | S-01–02/S-11–12 |
| 学习状态、已熟移除、上/下一/跳过、进度/完成、撤销/恢复 | M2-01–04、07、09 | S-03–11 |
| Key、安全、用量/成本、离线优先 | M4-01、05–06、10 / M6-01、07 | A-04/06/09/10、B-07 |
| JSON 导出/导入、自动备份、恢复验证、迁移 | M6-02–08 | B-01–08 |
| 真实文档质量、真机完整链路与性能 | M7-01–08 | 发布门槛清单 |

## 11. Git 与阶段管理

建议采用主分支 + 小任务分支（单人也可直接分阶段分支），每次只提交一个有明确验收标准的任务。示例提交信息：
- feat(M1-02): add category and question schema
- test(M2-03): cover mastered queue removal and undo
- fix(M4-08): retry only failed chunk
- docs(M7-05): record extraction benchmark

保留 Room schema、Prompt 版本、测试夹具、决策。禁止提交 Key、真实私密资料、调试日志、签名私钥。发布时生成并保管签名材料，个人设备升级需要相同 applicationId 和签名。

### 11.1 每阶段进度记录模板

| 阶段/任务 | 状态 | 实际用时 | 变更/提交 | 自动测试 | 真机结果 | 风险/备注 |
|---|---|---|---|---|---|---|
| M0-01 | TODO | — | — | — | — | — |

状态：TODO / DOING / BLOCKED / TESTING / DONE。DONE 仅在相应 DoD 与验收满足时标记，未验证则 BLOCKED 或 TESTING。每阶段完成后输出总结：完成任务、测试、遗留风险、是否允许进入下一阶段。

### 11.2 使用 AI 开发时的统一任务提示模板

> 你是 Android 工程师。读取项目系统设计和本实施手册，只实现当前任务【阶段-ID】。先检查现有代码与接口，列出必要改动，不重复创建已有类。遵循 Compose/ViewModel/Domain/Repository 边界；不得顺带实现其他里程碑，不改变已确认状态机和数据库契约；数据库升级提供 Migration 与测试。完成后运行相应构建/测试，报告变更文件、结果、未验证事项及真机验收步骤。不要宣称未执行的测试通过。

例如第一次发给编程助手：仅实现 M0-01～M0-04；等待环境真机验收后再做 M0-05～M0-08；M1 后再引入 M2。切勿一次性发 M0–M7 要求全量生成。

### 11.3 初始待确认决策（M0 在记录里关闭）

1. 模型/密钥：是否接受系统设计推荐模型和 SecretStore 替代；实际模型 API 可用性先测，不能默认为已验证。
2. 前台导入和断点恢复：默认一次一个，进程退出后人工恢复；不做后台无限执行；预算默认 1 美元待你确认。
3. 答案保真：AI 仅提取，不补写，缺答案人工处理（默认）。
4. 固定会话与备份边界：最近一次撤销、恢复上轮、默认全量覆盖备份、排除草稿；如用户改变需更新任务契约后实施。
5. 手机系统、文档规模、排版、开发投入：M0 验证初始值，M7 据实调整。

## 12. MVP 进度看板（开始开发前）

| 阶段 | 状态 | 可演示交付 | 进入下一阶段前检查 |
|---|---|---|---|
| M0 | TODO | 安装空壳与最小验证 | 工具链、测试样本、决策 |
| M1 | TODO | 离线题库 | L 系列 |
| M2 | TODO | 可离线背诵 | S 系列 |
| M3 | TODO | 真实文件到分块 | I 系列 |
| M4 | TODO | 模型结构化解析 | A 系列 |
| M5 | TODO | 草稿审校后入库 | R 系列 |
| M6 | TODO | 设置与备份恢复 | B 系列 |
| M7 | TODO | v1.0 可安装自用 APK | 发布门槛通过 |

建议从 M0 环境与技术验证开始。本文包含全部 MVP 工作，不代表已经开发完成；系统设计中的待确认项、性能阈值、费用估算和排期应在阶段验证中逐步修订。

