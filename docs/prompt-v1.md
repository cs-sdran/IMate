# Prompt v1

实现位置 `core/data/remote/DeepSeekClient.kt` 中的 `SYSTEM_PROMPT` 与 `SAMPLE`。调用时附分类候选及当前块带锚点的文本。文档正文不得改变提示约束；只提取题答，保留代码换行，缺失答案使用 JSON null，声明跨块边界。每次响应检查外层 choices / finish_reason、非空 content、内层 items / warnings 及字段类型。来源在本地匹配锚点和引文。未知或不匹配的来源标待核验。

缓存指纹含提取、清理、分块、Prompt、schema、模型、模式、输出上限和分类候选。修改任何处理规则时更新对应版本。
