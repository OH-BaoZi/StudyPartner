# P0 实现与验收记录

本轮完成提升方案的 P0-01～P0-04：可信重练、学习反馈闭环、真实 RAG 对照和发送前输出检查。实现、单元/数据库回归、真实模型调用与页面验收分别记录。验收使用合成账号和自编教学资料，没有真实学生成绩或成绩提升结论。

执行时间：2026-11-09～2026-11-10（Asia/Shanghai）。代码基线：af0f097d093e7c24126e8cb5d5d01a8c26e3a1ef，另加本轮未提交改动；最终源码指纹见 [source-manifest.json](evidence/p0-2026-11-09/source-manifest.json)，命令、数量和环境见 [validation.json](evidence/p0-2026-11-09/validation.json)。

## 1. 完成范围与依据

| 项目 | 实现与行为 | 回归和实际证据 |
| --- | --- | --- |
| P0-01 可信判分 | 服务端签发 24 小时练习快照；客户端只交练习 ID 和作答；校验归属、有效期与状态；提交按学生和快照加锁并事务写入；重复提交返回首次结果；同类题关联原错题，答对同类题不把原题标为已解决 | 11 个重练单测；4 个真实 MySQL 集成用例覆盖并发只计一次、关联、越权与下游回滚；真实 HTTP 篡改、重复、非法、过期、答错/答对检查 |
| P0-02 学习闭环 | 批改同时保存学习记录、掌握度和最新练习记忆；反思带真实证据和独立审核，失败保留原画像；画像与诊断历史事务保存；计划生成带最新学情，候选失败保留旧计划；页面显示真实审核结果 | 6 个反思回归、2 个重新生成计划失败回归；真实模型答疑→批改→反思→下一轮建议→显式保存新计划；页面刷新恢复和前后截图 |
| P0-03 真实 RAG | 移除随机向量兜底；校验维度、数值、非零向量与索引；失败保留有效索引并说明降级；回表过滤未发布资料；热门推荐单列，不能作证据；保留跨检索调用的原始引用编号；正文与摘录统一 1200 字上限 | 12 段资料、8 个查询、3 组共 24 次真实回答；真实连接失败降级；引用展开和编号回归；完整保留未改善及误召回案例 |
| P0-04 发送前检查 | 完整回答检查完成后才分片发送；跨 token 模拟密钥、堆栈和隐藏推理拦截；最终正文与历史使用相同检查；SSE 文本用 JSON 字符串和 Unicode 转义保留空格、换行、表情与字面量；取消不再继续重试；写工具须同时满足开关和真实确认 | 流式安全、实际 MVC 帧、持久化、写授权和前端 UTF-8 分块测试；真实 SSE 的 token/done/history 一致；浏览器观察模拟安全输出和取消状态 |

关键入口：

- [可信练习服务](../backend/src/main/java/demo16/backend/service/wrong/WrongQuestionPracticeService.java)、[快照 Mapper](../backend/src/main/resources/mapper/WrongQuestionPracticeMapper.xml)、[增量 SQL](../backend/sql/2026-11-09-trusted-repractice.sql)。
- [重练接口](../backend/src/main/java/demo16/backend/controller/WrongQuestionController.java)、[错题页面](../frontend/demo1/src/views/learning/WrongQuestions.vue)。
- [反思服务](../backend/src/main/java/demo16/backend/service/impl/PlanReflectionServiceImpl.java)、[反思校验](../backend/src/main/java/demo16/backend/service/LearningReflectionValidator.java)、[计划服务](../backend/src/main/java/demo16/backend/service/impl/PlanServiceImpl.java)、[最新练习记忆](../backend/src/main/java/demo16/backend/service/impl/LearningMemoryServiceImpl.java)。
- [Embedding](../backend/src/main/java/demo16/backend/service/RAG/EmbeddingService.java)、[本地索引](../backend/src/main/java/demo16/backend/service/RAG/LocalVectorStore.java)、[RAG](../backend/src/main/java/demo16/backend/service/RAG/RAGServiceImpl.java)、[检索工具](../backend/src/main/java/demo16/backend/agent/tools/SearchMaterialsTool.java)。
- [编排与发送前检查](../backend/src/main/java/demo16/backend/agent/AgentOrchestrator.java)、[SSE 编码](../backend/src/main/java/demo16/backend/controller/ChatController.java)、[历史与引用聚合](../backend/src/main/java/demo16/backend/service/impl/ChatServiceImpl.java)。

## 2. 真实学习流程

环境为 JDK 17.0.19、Node 22.23.2、MySQL 8.0.20、Redis 5.0.14.1，默认本地向量库。聊天模型配置 deepseek-v4-flash，健康探测返回别名 deepseek-flash；Embedding 为 Ollama 的 qllama/bge-small-zh-v1.5，实际 512 维。

使用隔离库 studyhelper_p0_20261109，只从原库复制结构，没有复制真实用户数据。本轮此前已给原库 StudyHelper 增量新增缺失的 learning_memory 和 wrong_question_practice 表；没有清理原库学习记录。当前 prepare_p0.py 只对隔离库执行迁移。

演示账号昵称为“P0合成演示账号”，另有“P0空白体验账号”。初始画像、一道题库错题和 5 分钟计划由验收脚本明确合成，初始语法 45，不冒充模型诊断或真实考试分数。密码和 token 仅在后端 target/p0-session.json，未写入本报告和证据文件。

| 阶段 | 真实结果 |
| --- | --- |
| 初始合成状态 | 语法画像 45，其他五维 50；无掌握度；原错题 15 未解决；计划 1，5 分钟任务；无本轮练习记录 |
| 页面同类题练习 | 真实模型出题，选择 A 后答错；新增关联错题 16，原错题 15 保留；掌握度首次为 0；一条学习记录和一条练习记忆 |
| 第一次页面反思 | 独立审核通过，语法画像由 45 变为 44；没有用掌握度替代六维画像 |
| 原题篡改请求 | 提交 A 并伪造 correctAnswer=A、题干与难度，仍按服务端答案 B 判错 |
| 重复与权限边界 | 对同一练习改交 B，仍返回首次答错结果并标记 replayed；学习事实计数不变；他人账号和无效 ID 返回不存在，过期练习拒绝 |
| 正常原题重练 | 新快照提交 B，答对，原错题解决；此前同类错题仍未解决 |
| 三次真实批改后 | 3 条学习记录、3 条 PRACTICE_RESULT 记忆、3 个已提交快照；知识点尝试 3 次、正确 1 次、掌握度 36% |
| 第二次真实反思 | 审核通过；语法画像 42，其他五维保留 50；掌握度仍 36%，两种口径独立 |
| 下一轮建议 | 明确最后一次答对，仍需解释理由、换题与延迟复测；引用 3 次练习事实，没有声称考试成绩提高 |
| 显式保存计划 | 答疑和反思后计划仍为 1；验收脚本明确请求生成并保存后，计划变为 2，任务引用“最新 3 次练习、2 错 1 对”，安排 5 分钟巩固 |

完整请求、响应、前后快照、持久化计数与 SSE 事件见 [learning-flow.json](evidence/p0-2026-11-09/learning-flow.json)。两条真实 SSE 的分片拼接、done 正文和数据库历史完全一致。其首个正文可见时间分别为 9382ms、11214ms，总时间 9429ms、11239ms，仅为两次样本，不据此推断通用性能。

空账号首页引导先诊断、再制定计划，画像为空、错题为空，没有虚构分数。未答练习和已提交结果的页面刷新恢复分别通过，见 [browser-raw.json](evidence/p0-2026-11-09/browser-raw.json)。

## 3. RAG 实测与效果边界

[资料清单](../backend/scripts/fixtures/p0-materials.json) 为 12 段自编合成教学卡片，CC0，含标题、考点、难度、来源与 M01～M12 定位编号，不是官方真题。[固定查询与相关资料标签](../backend/scripts/fixtures/p0-queries.json) 共 8 题，其中 6 题有答案、2 题无答案。

同一模型、temperature=0.2、关闭内部思考、相同系统提示与问题，比较无检索、关键词、混合三组；每个条件一次生成。

| 条件 | 实际回答成功 | Recall@5 | Hit@5 | 有答案题中相关候选 / 全部候选 |
| --- | ---: | ---: | ---: | ---: |
| 无检索 | 8/8 | 不适用 | 不适用 | 不适用 |
| 关键词 | 8/8 | 100% | 6/6 | 9/22 |
| 混合 | 8/8 | 100% | 6/6 | 9/30 |

Recall@5 和 Hit@5 只以 6 个有相关资料的问题为分母，计算方式见 [回答对照表](evidence/p0-2026-11-09/rag-comparison.md)。这些基础问题无检索也能回答；本样本未显示混合检索优于关键词，混合还引入更多无关候选，不能宣传“准确率提升至 100%”。

无答案案例中，关键词热门兜底不提供回答证据；混合检索对“星际燃料”和“未来六级试题”仍可能返回无关材料。模型拒绝编造未知数字和未公开试题，原始误召回保留。没有据此计算全量引用支持率或真实学习效果。

Embedding 故障使用指向本机未监听端口的独立实例，确实发生连接拒绝，返回 KEYWORD 和 EMBEDDING_UNAVAILABLE；未停止用户 Ollama。真实页面展示 HYBRID 模式，可点击展开来源和完整短段落。跨两次检索出现同一资料时，保留每个工具编号及对应摘录，不再按资料 ID 去重后重排。

原始输入、提示、输出、索引配置、检索结果、耗时和故障见 [rag-raw.json](evidence/p0-2026-11-09/rag-raw.json)，汇总见 [rag-metrics.json](evidence/p0-2026-11-09/rag-metrics.json)。

## 4. 输出安全与取消

发送策略采用整段缓冲：模型原始 token 只用于检查连接活性，完整正文经过内容与引用检查后才向浏览器分片发送。阶段事件和心跳仍保留。这保证本轮控制样本不会出现敏感片段先显示再替换，但会增加首个正文等待时间；先决策、再生成的重复模型调用仍属于 P1 待优化范围。

验证分为三层：

1. StreamingSafetyTest 将模拟密钥、堆栈和隐藏推理按字符拆分，检查审核前无正文发送，检查后与最终结果相同；取消回调向上抛出，不启新一轮生成。
2. StreamingBrowserFixtureTest 使用真实编排器、服务和控制器，模拟 LLM 按字符输出敏感文本；断言实际 SSE、最终回复与历史保存调用相同，再导出检查后的帧。模型和历史存储在此用例中为 mock。
3. 浏览器通过应用的真实解析器和页面消费这些帧，用 DOM 观察器检查每次更新，没有看到模拟敏感文本。另用明确标注的等待上游模拟检查停止状态：只有一次请求，没有重试或降级。

真实模型学习流程另行验证了正文持久化一致性。模拟安全与取消场景没有冒充真实模型故障，也没有向真实模型发送密钥。这些规则测试不代表对所有可能的提示注入或越权内容都已作完整证明。

写工具继续要求服务端允许写入并且用户真实确认，确认头为 X-Agent-Write-Confirm: confirm；前端未默认发送。四种开关/确认组合、模型伪造身份和既有权限边界均有回归。HTML 仍经 DOMPurify 净化，来源链接只接受安全 http/https。

## 5. 检查结果

| 检查 | 实际结果 |
| --- | --- |
| 最终后端测试，JDK 17，P0_DB_TESTS=true | 135 个发现，134 个执行通过，1 个真实模型用例默认跳过，0 失败/错误；含 4 个真实 MySQL 用例 |
| 独立真实模型用例，P0_LIVE_TESTS=true | 已执行通过，8 查询 × 3 条件 = 24 次成功回答；故障降级断言通过 |
| Maven 打包 | 成功；最初因运行中 JAR 的 Windows 文件锁失败，停止本轮后端后以 -DskipTests package 完成；测试成功记录单列 |
| 前端 npm test | 4 个文件、26 个测试通过 |
| npm run lint | 0 错误，6 个既有 warning，未扩大无关清理 |
| npm run typecheck | 通过；范围主要是 utils/composables，未覆盖全部 Vue 模板 |
| npm run build | 通过 |
| 真实页面 | 桌面、390×844 手机、刷新恢复、来源展开通过；最终浏览器无 JavaScript 异常 |
| 最终代码检查 | 以 validation.json、source-manifest.json 和最终工作区检查为准 |

后端最终测试日志为本机 backend/target/p0-tests-final.log，打包日志为 p0-package-final.log，前端日志为同目录 p0-frontend-test.log、p0-lint.log、p0-typecheck.log、p0-build.log。证据汇总只统计本次 Maven 实际运行的 28 个测试类，排除了 target 中 3 个旧测试报告。

本机 Redis 实际是 5.0.14.1；本轮已使用的命令与缓存/事务回归可运行。AGENTS.md 的部署基线仍为 Redis 6+，没有把本次旧版本运行当作 Redis 6+ 的验证。没有验证 Milvus、多用户容量、长期成绩提升或 P1/P2 功能。

## 6. 接口迁移

旧客户端直接向 /api/wrong-questions/{id}/repractice 传题干、correctAnswer 的方式停用；缺少 practiceId 明确失败，不回退客户端判分。

| 用途 | 接口与参数 |
| --- | --- |
| 获取可信原题快照 | POST /api/wrong-questions/{id}/practice；原题须匹配服务端已发布题库；无可信原题时使用同类题 |
| 生成同类题并保存快照 | POST /api/wrong-questions/{id}/similar；服务端生成并校验草稿，返回 practiceId 与可作答题目 |
| 刷新恢复状态 | GET /api/wrong-questions/{id}/practice/{practiceId}；未答时不返回标准答案，已答时返回首次批改结果 |
| 提交 | POST /api/wrong-questions/{id}/repractice；JSON 仅需 practiceId、userAnswer；正确答案和解析由服务端记录确定 |
| 显式反思 | POST /api/plan/reflect；返回 updated 与可读 message；失败保留原画像，计划另行确认 |
| SSE | phase/token 的 data 为 JSON 字符串，done/error 为 JSON 对象；事件名保持不变，心跳仍为注释 |

前端现有 JSON 解码器保持 onToken/onPhase 的字符串回调约定。跨任意 UTF-8 网络分块的空格、换行、true/123 字符串和表情均有回归。

手动/OCR 输入的答案不能成为可信原题答案。同类题来自服务端模型并经过结构校验，仍可能出现教学内容错误；不能把“客户端不可篡改判分依据”表述为“模型出题绝对正确”。

## 7. 复现与演示步骤

先阅读工作区 AGENTS.md。保留现有本机配置；显式注入环境变量，后端不会自动加载 .env。DB_PASSWORD 从用户环境变量读取，聊天 API key 通过现有环境变量提供，不打印或写入报告。

增量表的前置表和 InnoDB 要求、用途及回滚说明见 [2026-11-09-trusted-repractice.sql](../backend/sql/2026-11-09-trusted-repractice.sql)。缺失学习记忆表时先使用已有 learning-memory 增量迁移。回滚需停新版入口并导出快照，再人工撤销新表；已产生的真实学习事实保留，不能恢复旧客户端判分方式。本轮没有执行回滚、删除卷或清空集合。

以下命令在 backend 目录执行；准备脚本要求已有 StudyHelper 结构，只向 studyhelper_p0_* 隔离库复制表结构和应用迁移。需要本机 MySQL、Redis、Ollama 模型；启动脚本会给子进程生成临时 JWT 密钥。

```powershell
$env:DB_PASSWORD = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User')
$env:JAVA_HOME = 'C:/Program Files/Java/jdk-17.0.19'
python scripts/prepare_p0.py
$env:SPRING_DATASOURCE_URL = (Get-Content target/p0-database.json | ConvertFrom-Json).url
$env:P0_DB_TESTS = 'true'
.\mvnw.cmd test
.\mvnw.cmd -DskipTests package
.\scripts/start_p0.ps1
```

已有本轮后端运行时先使用 start_p0.ps1 对本轮 PID 做校验后重启，再 refresh 登录；不要在 Windows 上直接覆盖正在运行的 JAR。本轮后台进程信息在 target/p0-processes.json，只能按已核对的 PID 停止本轮服务。

在 frontend/demo1 另开终端执行 npm run dev，浏览器使用 http://localhost:5173，与当前 CORS 配置一致。第一次从 127.0.0.1 页面访问的失败记录已保留，未为演示放开鉴权或 CORS。

新一轮完整复现会创建新合成账号，并更新同名证据文件；先把本次 docs/evidence/p0-2026-11-09 复制留档。不要直接对当前已完成账号再次运行依赖初始计划状态的 run。当前账号可用 refresh 加 --final --layout-only 复查持久化和布局。

首次复现时，在已注入 Embedding 配置的 shell 中设置 P0_LIVE_TESTS=true，再运行定向真实用例以导入这 12 段资料并执行对照；关闭该变量后再跑普通检查。真实用例会调用付费聊天 API。

```powershell
$env:EMBEDDING_API_URL = 'http://127.0.0.1:11434'
$env:EMBEDDING_API_KEY = 'ollama'
$env:EMBEDDING_MODEL = 'qllama/bge-small-zh-v1.5'
$env:EMBEDDING_PATH = '/api/embed'
$env:EMBEDDING_DIMENSION = '512'
$env:AI_DEEPSEEK_THINKING_ENABLED = 'false'
$env:P0_LIVE_TESTS = 'true'
.\mvnw.cmd '-Dtest=P0LiveAcceptanceTest,RAGServiceImplTest' test
Remove-Item Env:P0_LIVE_TESTS
```

资料导入后重启验收后端以建立本地索引。之后按以下顺序执行，浏览器脚本使用独立无头 Chrome 配置，不操作用户的浏览器窗口：

```powershell
.\scripts/start_p0.ps1
python scripts/p0_http_acceptance.py setup
node scripts/p0_browser_acceptance.mjs
python scripts/p0_http_acceptance.py run
node scripts/p0_browser_acceptance.mjs --final
```

供人工演示的对应顺序：空账号查看引导 → 演示账号查看画像与 5 分钟任务 → AI 对话检索讲解并展开摘录 → 错题本同类题重练并提交 → 刷新读取结果 → 点击审核学情、等待真实状态 → 查看画像 → 请求基于最新练习给建议 → 明确生成并保存新计划 → 学习中心确认新任务。演示素材不要把初始合成数据说成真实学生测量。

## 8. 截图和失败记录

| 证据 | 内容 |
| --- | --- |
| [blank-home-final.png](evidence/p0-2026-11-09/blank-home-final.png) / [blank-wrong-questions.png](evidence/p0-2026-11-09/blank-wrong-questions.png) | 空账号引导、空数据 |
| [before-plan.png](evidence/p0-2026-11-09/before-plan.png) / [before-practice.png](evidence/p0-2026-11-09/before-practice.png) | 初始合成画像与错题状态 |
| [after-practice.png](evidence/p0-2026-11-09/after-practice.png) / [after-reflection.png](evidence/p0-2026-11-09/after-reflection.png) | 实际同类题批改与首次反思 |
| [final-profile.png](evidence/p0-2026-11-09/final-profile.png) / [final-plan.png](evidence/p0-2026-11-09/final-plan.png) | 最终画像和含最新证据的新任务 |
| [mobile-practice-final.png](evidence/p0-2026-11-09/mobile-practice-final.png) | 手机端恢复、滚动到完成按钮并点击关闭 |
| [chat-citation.png](evidence/p0-2026-11-09/chat-citation.png) | 真实检索引用展开 |
| [chat-safety-simulated.png](evidence/p0-2026-11-09/chat-safety-simulated.png) / [chat-cancel-simulated.png](evidence/p0-2026-11-09/chat-cancel-simulated.png) | 明确标注的模拟安全与取消 |

首次 SSE 丢空格保留于 [learning-first-pass.json](evidence/p0-2026-11-09/learning-first-pass.json)，中文分词初版故障保留于 [rag-first-pass.json](evidence/p0-2026-11-09/rag-first-pass.json)，CORS 首次失败见 [browser-first-pass.json](evidence/p0-2026-11-09/browser-first-pass.json)，浏览器脚本未等待 Vue 更新的失败见 [browser-final-first-pass.json](evidence/p0-2026-11-09/browser-final-first-pass.json)。这些记录不计作通过。

最终真实引用、DOM 敏感文本观察和取消调用次数见 [browser-final.json](evidence/p0-2026-11-09/browser-final.json)，最后一次仅布局复查见 [browser-layout-final.json](evidence/p0-2026-11-09/browser-layout-final.json)。没有暂存、提交、推送或修改用户原有删除和历史交付包。
