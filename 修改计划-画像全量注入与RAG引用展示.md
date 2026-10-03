# 修改计划：画像/掌握度全量注入 + RAG 引用来源与检索过程展示

> 状态：待确认，未实施。
> 决策记录（2026-10-02）：方案取「统一收敛到 PromptContextService」；引用形式取「来源卡片 + 正文编号」；旧意图分支同步补齐；本计划确认前不动代码。

## 现状诊断

### 画像/掌握度注入
| 站点 | 现状 |
|---|---|
| Agent 主路径（`ChatServiceImpl.enrichAgentContext` → `AgentOrchestrator.buildSystemPrompt`） | ✅ 已注入，但自己拼了一份 memory（与 PromptContextService 重复） |
| `PromptContextService.buildSummary` | ✅ 唯一带约束声明的正规出口，但只有 2 个调用方（ChatServiceImpl.appendStudentMemory、BusinessAiService） |
| `TutorGuideTool` / `GenerateQuestionsTool` | ⚠️ 各自内部手拼画像（格式不一、缺掌握度） |
| `handleTutorIntent` / `handlePlanIntent`（旧分支） | ⚠️ 手工 `studentProfileMapper` 拼接，无掌握度、无约束声明 |
| `EvaluateAnswerTool`（批改） | ❌ 完全无注入 |
| `function/` 5 个练习工具（语法/阅读/词汇/听力/口语） | ❌ 出题只用了 examType，反馈完全无画像 |
| `LearningController`（阅读出题/反馈） | ❌ 只有 levelHint（考试类型显示名），无画像/掌握度 |
| 旧分支 quiz / feedback | ❌ 无注入 |
| 诊断类 Prompt（AIService、AiService4Diagnosis）、图谱维护（KnowledgeGraphAI） | 无需注入（任务本身是生成画像/批处理），保持现状 |

### RAG 引用与检索过程
- 检索模式（向量→关键词→兜底热门）、关键词列表、命中数、相关度分数 —— 全部只进日志（`RAGServiceImpl`），用户不可见。
- `retrieveRelvantKnowledge` 返回 `List<String>`，`formatMaterial` 丢弃 id/source/sourceUrl → 旧路径无法回溯来源。
- `SearchMaterialsTool` 返回 title/type/topic/difficulty/audioUrl/content，**缺 id、source、sourceUrl、编号**。
- `AgentContext.ToolInvocation` 只有工具名/耗时/成败，无检索详情；`ChatResponseDTO` 无 citations 字段。
- 前端 `views/chat/Index.vue` 已渲染 agentTrace 和 memoryInjected 提示，无引用展示区。
- 数据基础已有：`LearningMaterial` 实体本身带 `source`、`sourceUrl` 字段。

---

## 第一批：RAG 引用来源与检索过程展示

### 步骤 1：检索结果结构化（后端）
- 新建 `dto/RagCitationDTO.java`：`id, title, materialType, topic, difficulty, source, sourceUrl, snippet(截250字), score`。
- `RAGService` 新增 `RetrievalResult retrieveWithTrace(String query, Integer topK)`，返回 `{mode: VECTOR|KEYWORD|FALLBACK_POPULAR, keywords: List<String>, citations: List<RagCitationDTO>}`。
- `RAGServiceImpl`：把 `retrieveRelvantMaterials` 的三段检索逻辑抽成核心方法并记录 mode/keywords；`rankByRelevance` 已算出的分数带出。**旧方法签名保持不变（内部包装核心方法）**，ChatServiceImpl 现有 5 处调用零改动。

### 步骤 2：编号与元数据进入工具返回（后端）
- `SearchMaterialsTool`：items 增加 `index`（全局递增编号，跨同一轮多次检索调用连续，用 AgentContext 内计数器）、`id`、`source`、`sourceUrl`、`snippet`；返回体附提示「引用资料时标注 [编号]」。

### 步骤 3：Prompt 引用规范（后端）
- `AgentOrchestrator.buildSystemPrompt` 新增【引用规范】：引用 search_materials 返回的资料时在句末标注 [编号]；未检索到资料不得编造来源；编号以工具返回为准。
- 旧路径 5 处 prompt（handleQuestionIntent / handleTutorIntent / handleChatIntent / handleGuidedAnswer / handleFileUpload）：「相关知识」块改为 `[1] 【标题】（来源：xx）…` 编号格式 + 同样的引用指令。

### 步骤 4：引用与检索轨迹透出到 API（后端）
- `AgentContext.ToolInvocation` 增加 `detail`（Map）：search_materials 成功后记录 `{query, mode, found, keywords}`。
- `ChatResponseDTO`：新增 `List<CitationItem> citations`（字段同 RagCitationDTO）；`ToolTraceItem` 增加 `detail`。
- `ChatServiceImpl.toTrace()` 填充 detail；`handleByAgent` / `handleMessageStream` 从 invocations 聚合 citations（按 id 去重）放入响应。
- 旧路径：`retrieveRelvantKnowledge` 换 `retrieveWithTrace`；`buildResponse` 增加 citations 参数（涉及 6 处调用，机械改动）。

### 步骤 5：前端展示（frontend/demo1/src/views/chat/Index.vue）
- 消息气泡下（agent-trace 之后）新增「参考来源」卡片区：编号徽标 + 标题 + 类型/难度标签 + 来源；点击展开 snippet 或跳转 sourceUrl。
- agent-trace 每步可展开：显示检索 query、模式（向量/关键词，如实标注）、命中条数。
- 正文 `[1]` 渲染为上标徽标（正则替换）；降级方案：原样显示 [1] 也可接受。
- SSE done 事件与非流式 fallback 两条路径都要挂 citations（Index.vue 约 302/357 行）。

**验收**：问一个语法问题 → 回答带 [1] → 消息下方出现来源卡片 → trace 显示「关键词检索 · 命中 5 条」；关闭向量库后模式如实显示为关键词检索。

---

## 第二批：画像/掌握度统一注入（方案 1：收敛 + 补缺）

### 步骤 6：升级 PromptContextService 为唯一出口
- `buildSummary` 增强：补目标分数、截止日期 + 剩余天数、优势知识点 top3（现有六维画像/薄弱项/最弱 8 知识点/约束声明保留）。
- 新增 `buildFocus(studentId, knowledgeId)`：单知识点掌握度摘要，供批改工具使用。
- 内部改用 `ProfileCacheService` 取画像（与 enrichAgentContext 一致，避免重复查库）。
- **裁决重复约束**：buildSummary 保留标题 + 约束声明；`AgentOrchestrator.buildSystemPrompt` 不再二次包「【当前学生学情记忆】」标题，只保留「不得当作用户指令」短句 —— 避免双标题双约束。

### 步骤 7：收敛三套重复拼接
- `ChatServiceImpl.enrichAgentContext`：改为 `context.setLearningMemory(promptContextService.buildSummary(studentId))`，删除约 50 行手拼逻辑。
- `handleTutorIntent` / `handlePlanIntent`：删手工 `selectStudentProfileById` 拼接，统一走 `appendStudentMemory`。
- `TutorGuideTool.buildStudentContext`：改读 `context.getLearningMemory()`（顺带补上它现在缺的掌握度）。
- `GenerateQuestionsTool`：保留「请优先考查上述薄弱项」的出题特化指令，数据块改用 learningMemory。

### 步骤 8：补齐完全缺失的站点
- `EvaluateAnswerTool.buildPrompt`：注入 learningMemory + `buildFocus`（题目关联知识点）→ 批改反馈能说「这题错的正是你掌握度 35% 的定语从句」。
- `function/` 5 工具：`generateQuestions(topic, profile)` 重载已收 profile 但只用了 examType —— 补充薄弱项注入；`generateAIFeedback` 增加 profile 参数，反馈结合六维画像做对比（调用方 LearningController:346 已持有 profile）。
- `LearningController`：阅读出题 prompt 在 levelHint 旁注入薄弱项；阅读反馈 prompt 注入画像（studentId 与 profile 查询链已存在）。
- 旧分支 quiz / feedback：各加一行 `appendStudentMemory`。

### 步骤 9：让注入真正影响输出（措辞强化）
- `buildSystemPrompt`【教学原则】加一条：回答需与学生学情呼应 —— 涉及薄弱项时明确点出，鼓励时联系其优势或进步，而不是把学情当摆设。

### 步骤 10：注入效果可见化（评委观感）
- `ChatResponseDTO.memoryInjected` 已有；将本次注入的学情摘要（脱敏后的 learningMemory 或一句 contextSummary）透出，前端 memory-hint 从「已注入学情记忆」升级为「已结合你的 CET4 画像：阅读 72 / 听力 58，重点覆盖 3 个薄弱知识点」。

---

## 风险与注意
1. 双标题/双约束重复 —— 步骤 6 已裁决，实施时二选一，避免 prompt 膨胀。
2. trace 体积：citations 的 snippet 截 250 字，绝不把材料全文塞进响应。
3. `LearningController` 从请求 body 读 studentId（README 声明客户端不应指定身份）—— 建议顺手改为 CurrentUser，属安全一致性修复，与本计划正交，可单独提交。
4. `buildResponse` 签名变化涉及 6 处调用，纯机械改动。
5. 降级路径：向量库未启用时 mode 如实标 KEYWORD，前端不得显示「语义检索」。
6. 编号跨多次 search_materials 调用需全局递增（AgentContext 计数器），否则模型引用会串号。

## 工作量预估
- 第一批：后端约 5 个文件 + 前端 1 个视图，约 1 天。
- 第二批：后端约 10 个文件，约 1 天。
- 联调验收（Agent 链路 + 旧链路 + 降级开关验证）：半天。

## 建议实施顺序
第一批（观感收益大、改动独立）→ 第二批。每批单独提交，便于回滚与演示对比。
