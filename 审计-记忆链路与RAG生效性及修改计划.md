# 审计与修改计划：RAG 生效性、持久化、长短期记忆

> 状态：审计完成，待确认，未修改任何代码。
> 审计日期：2026-10-02。基于静态代码审查 + 运行环境探测（端口/环境变量），后端当时未运行，无运行日志可查证。

## 三个问题的直接回答

### Q1：RAG 现在启动效果了吗？
**机制在运行，但你感受到的"RAG"大概率只是关键词匹配 + 热门资料兜底，语义检索（向量）很可能从未生效。**

证据链：
1. `application.yml`：`vector.store=local` → 走 `LocalVectorStore`（纯内存暴力余弦，**重启即重建，不落盘**）。
2. `LocalVectorStore.buildIndexOnStartup`：先探活 Embedding → 当前环境变量指向本地 Ollama（`localhost:11434`）→ **审计时刻 Ollama 未运行**（端口探测 False）。Ollama 不在 → 索引保持为空 → 向量检索永远返回空 → 静默回退关键词检索。**只要演示时忘了开 Ollama，语义检索就全程失效，且无任何用户可见提示。**
3. 关键词检索：中文 bigram + 英文分词 → LIKE 多词查询 → 打分（标题5/主题3/标签3/内容1 + 热度加权）→ 全不中时**兜底返回热门资料**（`selectPublishedTop`）→ 每次回答"检索"都返回差不多的热门内容 → 体感"RAG 没用"。
4. 资料库很小：种子资料仅 `seed_grammar_materials.sql` + `seed_reading_materials.sql` 两个文件（各一个多值 INSERT，估算几十条），关键词命中面窄。
5. Agent 主路径（默认聊天路径）里 RAG 只在模型**自主调用** `search_materials` 时触发；旧分支虽然每次都检索但默认不执行。是否经常触发无任何观测手段。
6. 代码质量正面确认：`embedStrict`/`batchEmbedStrict` 防住了"随机向量污染索引"（宁可不建索引也不写假向量）；`textToVector`（硬编码 `/v1/embeddings`，对 Ollama 会打错路径）已确认**无调用方，是死代码**，不影响现网。

### Q2：持久化是否起效？
分层结论：

| 数据 | 存储 | 状态 |
|---|---|---|
| 聊天历史 chat_history | MySQL | ✅ 每轮对话都落库，起效 |
| 学习资料/画像/掌握度/学习记录 | MySQL | ✅ 起效 |
| 向量索引 | **内存**（LocalVectorStore） | ❌ 不持久化，重启重建；重建依赖 Ollama 在线 |
| RAG 检索缓存（rag:material:*，60min） | Redis | ⚠️ 取决于 Redis 是否在跑；**代码全部静默降级，起没起效外部无法感知** |
| 画像缓存（student:profile:*，30min） | Redis | ⚠️ 同上；一致性 OK（保存画像时 `updateCache` 同步刷新） |

细节：`ProfileCacheService.evicProfileCache` 无任何调用方（死代码，无害）；Redis 探测当前 False（未启动）。

### Q3：长期/短期记忆为什么没感觉？

**短期记忆（当前会话上下文）— 有一个 bug 级问题：**
- `ChatHistoryMapper.xml:7` `selectBySessionId`：**没有 ORDER BY、没有 LIMIT**。
  - 后果 1：对话顺序靠 MySQL 偶然按主键序返回，**不被保证**（数据量上来或走二级索引时可能错乱）；前端历史渲染走同一条 SQL，同样受影响。
  - 后果 2：`ChatServiceImpl.getRecentContext(sessionId, 10)` 和 `buildAgentHistory`（注释写"只取最近 6 轮"）的 **limit 参数全被忽略**——整个会话的全部历史都被灌进 prompt。长会话 token 爆炸、响应变慢、模型注意力被稀释 → 这就是"短期记忆没感觉"的直接原因：不是没记住，是历史太长淹没了重点。
  - 旧分支还会把刚保存的当前消息当历史重复注入（Agent 路径已用 `historyWithoutCurrent` 修复，旧分支没有）。

**长期记忆（画像 + 掌握度）— 注入存在，但记忆几乎不会成长：**
1. 注入本身有：Agent 系统提示词带画像 + 掌握度（`enrichAgentContext` → `buildSystemPrompt`）。
2. 但**写入点只有两个**：① 诊断（生成画像）；② 学习计划任务提交（`LearningServiceImpl:208` → `updateByWeakPoints`）。
3. **日常聊天和 Agent 做题完全不积累记忆**：
   - `ChatServiceImpl.updateProfileAfterInteraction`（`ChatServiceImpl:537`）是**空壳**——只有一行 log.info，三处调用全部无效。方法名承诺的事从未发生。
   - Agent 闭环「出题 → 作答 → 批改」（`GenerateQuestionsTool` → `EvaluateAnswerTool`）**不回写掌握度、不回写画像**。`EvaluateAnswerTool.execute` 批改完直接返回，没有任何持久化。
   - 结果：一个不走"学习计划"的学生，聊一百句、做一百道题，六维画像和知识点掌握度纹丝不动 → 长期记忆当然"没感觉"。
4. 前提条件：学生若从未完成诊断，画像为 null，注入的是"暂无数据"——也没感觉。

---

## 修改计划（三批，按优先级）

### 第一批：bug 修复（半天）
1. **短期记忆 SQL 修复**（`ChatHistoryMapper.xml`）：
   - `selectBySessionId` 加 `ORDER BY created_at ASC, id ASC`；
   - 加 `LIMIT #{limit}`，`ChatHistoryService.getBySessionId` 带 limit 参数，`getRecentContext` 的 10 条与 `buildAgentHistory` 的 12 条（6 轮）真正生效；
   - 前端历史加载走同一条 SQL，排序修复后自动受益。
2. 旧分支"当前消息重复注入"修复（对齐 Agent 路径的 historyWithoutCurrent 做法）。
3. **验证清单**（需后端启动后人工过一遍）：开 Ollama → 启动后端 → 看启动日志是否出现「本地向量库构建完成：N 条向量」；Redis 启停两种状态下对话，观察 second 响应延迟。

### 第二批：长期记忆闭环（1 天，体感提升最大）
4. **落地 `updateProfileAfterInteraction`**：Agent 运行结束后，若本次存在出题/批改交互，把结果写入掌握度（复用 `updateByWeakPoints`），并把"薄弱点变化"同步到画像（或先累计、每 N 次练习汇总更新一次）。
5. **`EvaluateAnswerTool` 批改后回写**：execute 末尾调用 `knowledgeMasteryService.updateMastery(studentId, knowledgeId, correct, total)`；知识点由出题工具在生成时标注并随题目传递（生成 prompt 已要求返回 `knowledgePoint` 字段，链路是通的）。
6. **记忆成长可见化**：注入的 memory 在掌握度变化后自然变化；前端 memory-hint 升级为「你本周掌握了 2 个知识点，薄弱点从定语从句变为虚拟语气」（与上份计划步骤 10 合并做）。
7. 顺手清理：`evicProfileCache` 接入画像更新路径或删除；`textToVector`/`batchTextToVector` 死代码删除。

### 第三批：RAG 稳定性与可观测（1 天）
8. **状态自检接口** `/api/rag/status`：返回 `{vectorStoreImpl, indexSize, embeddingAvailable, mode}`，启动后一眼确认向量库是否真的建起来了——直接回答"RAG 生效了吗"。
9. **检索过程透出**（即上份计划第一批的步骤 1-5：citations + 编号引用 + trace 详情）：把「向量/关键词/兜底、命中几条」给用户看，兜底命中如实标注。
10. **Embedding 依赖加固**：Ollama 未运行时在启动日志 WARN 之外，于 `/api/rag/status` 和对话 trace 中明确标注"语义检索不可用，当前为关键词检索"；可选增强：向量索引持久化到本地文件，重启不重建（Ollama 只在资料变更时需要）。
11. **资料库扩充与去重**：种子资料从几十条扩到数百条；兜底热门资料逻辑排除"最近已推荐"，避免每次都返回同几条。

## 与上一份计划（画像全量注入 + RAG 引用展示）的关系
- 本计划第三批第 9 条 = 上一份计划的第一批，实施时合并执行即可。
- 本计划第二批第 6 条 = 上一份计划的步骤 10。
- 上一份计划步骤 6-9（画像统一收敛 + 补缺注入）仍独立有效，建议排在本计划第一批之后执行。

## 工作量汇总
- 第一批 0.5 天（含人工验证）
- 第二批 1 天
- 第三批 1 天（若与上份计划第一批合并，去重后约 1.5 天）
