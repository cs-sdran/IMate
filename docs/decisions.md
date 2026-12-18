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
