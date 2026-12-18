# 实施决策

| 事项 | 采用方案 | 验证状态 |
| --- | --- | --- |
| 项目 | 单 `:app`、`com.imate.recite`、Kotlin 2.0.21、Compose、AGP 8.7.3、Gradle 8.10.2 | 构建工具链已准备 |
| SDK | min API 26、compile/target API 35 | SDK 本地安装；目标手机待确认 |
| 存储 | Room 1，首次发布前统一首版 schema，业务状态存稳定字符串，没有 destructive migration | schema 由 KSP 生成 |
| Key | Android Keystore AES/GCM，私有 SharedPreferences 仅存密文与 IV | 真机密钥存取待测 |
| 模型 | `deepseek-flash`、`reasoning_effort=none`、JSON Object、max tokens 8000、固定 HTTPS endpoint | 2026-12-18 官方接口文档核对，实际请求待测 |
| 估价 | 默认预算 1 USD；Flash 峰时无缓存输入 0.3 USD、输出 1.2 USD/百万 token，用户可调整；输入字符计数仅用于估算 | [DeepSeek 官方定价](https://api-docs.deepseek.com/quick_start/pricing/)；保守按无缓存估算 |
| 导入 | 用户前台触发、单任务、独立块及不可变缓存，进程终止后显式恢复 | 逻辑已实现，真实设备和网络回归待测 |
| 内容 | 保留原答案；缺答案保留 null；模型结果隔离到草稿，确认事务才可写正式题库 | 源校验与人工审核入口已实现 |
| 重复题（0.1.1-dev） | 用户要求自动保留一条；入库时按规范化题干匹配，优先保留原正式题及学习状态，新增来源，仅在原题缺少答案时补充；相似候选可选审核 | 保留 Room v1 schema，重复入库事务回归覆盖 |
| 刷题 | 固定随机/顺序队列，背熟移除，最近一次撤销，恢复原队列和游标 | reducer JVM 测试通过，Room/设备待测 |
| 备份 | v1 JSON 全量覆盖，经预校验、哈希绑定、旧库备份与 Room 事务 | codec 单测通过，SAF/覆盖恢复待测 |

官方 API 参数参考 [Chat Completions](https://api-docs.deepseek.com/api/create-chat-completion/)。真实 API 未发送请求，也未验证账户余额或模型对目标资料的效果。

## v0.2 项目专属题库

- `Category` 保留物理表名与旧 ID，增加 `kind`；唯一索引为 `(kind, normalizedName)`。`Question.categoryId` 仍是唯一非空归属外键。
- Room 从 v1 显式升级至 v2，旧类别、题目、学习状态、来源和会话原样保留。旧任务归为 GENERAL；增加独立目标、模型和分类候选快照。草稿分类可空，项目任务固定目标在客户端和事务内验证。
- 使用 `GENERAL_CLASSIFY_V1` / `PROJECT_SPLIT_V1` 两个模式指纹，项目不带分类候选和项目名称/ID，项目间相同解析配置的内容缓存可以复用。旧通用任务保留成功块，只有旧配置可验证时继续；新任务使用模式隔离指纹。
- 根据用户明确要求，规范化题干完全重复时仍自动保留一条。范围为全部通用分类或单个项目，保留已有题及学习状态、补充缺失答案并合并来源。相似题允许可选审核。不同项目或通用与项目之间禁止合并。
- 学习会话继续使用同一个固定队列 reducer。新增范围类型，旧会话在解码时解释为通用全库或通用分类，项目删除事务内结束该项目会话。
- 备份格式升级为 JSON v2，保留 v1 恢复能力；恢复旧备份前明确提示当前项目也会被覆盖清除。
