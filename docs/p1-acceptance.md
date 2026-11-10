# P1 实现与验收记录

核对日期：2026-11-10，Asia/Shanghai。基线提交 `af0f097d093e7c24126e8cb5d5d01a8c26e3a1ef`，在已有 P0 工作副本上继续修改，未提交。最终改动文件摘要见 [source-snapshot.json](evidence/p1-2026-11-10/source-snapshot.json)。本记录只覆盖提升方案的 P1-01～P1-04；此前 P0 证据保持独立。

四项 P1 的代码已落地，自动回归与真实接口主流程已有证据。**尚不能标为全部验收通过**：四类视觉样本受模型容量限制；当前 Chrome 的 GPU 子进程访问被拒，桌面和手机实际页面验收未完成。组件测试不替代真实浏览器验收。

## 1. 实现范围

| 项目 | 当前行为 | 实现入口与证据 |
| --- | --- | --- |
| P1-01 推荐依据 | 计划任务、练习结果和已保存的下一轮安排展示真实画像、掌握度与学习记录；保存时快照包含记录 ID、时间、上一计划及任务保留/新增/移除。无画像、未关联知识点、手动任务和旧计划分别说明。生成/保存计划前确认，失败保留原计划。展示不增加模型调用，不把事实快照冒称为模型内部决策 | [RecommendationEvidenceService](../backend/src/main/java/demo16/backend/service/RecommendationEvidenceService.java)、[依据组件](../frontend/demo1/src/components/learning/RecommendationEvidence.vue)、[计划页](../frontend/demo1/src/views/plan/Overview.vue)、[真实接口记录](evidence/p1-2026-11-10/http-flow.json) |
| P1-02 类型与拆分 | 定义消息、引用、工具轨迹、错误、画像、计划及推荐依据类型；为聊天/计划/画像关键响应补声明；聊天拆为历史、消息、引用、工具状态和输入，首页拆为概览、任务、进度。继续复用流式、语音、Markdown 和路由懒加载 | [learning.ts](../frontend/demo1/src/types/learning.ts)、[聊天组件](../frontend/demo1/src/components/chat/ChatMessage.vue)、[首页组件](../frontend/demo1/src/components/dashboard/StudyOverview.vue)、[类型配置](../frontend/demo1/tsconfig.vue.json)、[构建大小](evidence/p1-2026-11-10/build-size.json) |
| P1-03 调用与恢复 | Agent 已生成最终正文时直接审核并分片，去掉第二次生成；统计模型决策、工具、首个可见正文和总耗时。一次发送的自动重试、普通请求降级及人工重试共用 requestId；持久请求账本去重用户消息与写工具。完成结果包含引用、轨迹、耗时，可跨进程重启回放。显式停止校验本人身份并取消上游模型订阅 | [AgentOrchestrator](../backend/src/main/java/demo16/backend/agent/AgentOrchestrator.java)、[请求账本](../backend/src/main/java/demo16/backend/service/chat/OperationRequestService.java)、[取消客户端](../backend/src/main/java/demo16/backend/ai/client/DeepSeekAiModelClient.java)、[useChatStream](../frontend/demo1/src/composables/useChatStream.ts)、[性能原始记录](evidence/p1-2026-11-10/performance-summary.json) |
| P1-04 多模态衔接 | 校验图片实际内容、格式、大小、尺寸；OCR 返回可编辑草稿，图中没有答案/知识点/难度时保留未知；确认保存去重，仍为未经验证的手动来源。已保存题可讲解、生成可信同类题、批改并进入复习。语音不可用可文字作答；文本评价不展示发音分，异常不编分，学习记录保存失败明确提示并允许保留回答重试 | [图片校验](../backend/src/main/java/demo16/backend/service/wrong/QuestionImageValidator.java)、[草稿服务](../backend/src/main/java/demo16/backend/service/wrong/WrongQuestionDraftService.java)、[错题页](../frontend/demo1/src/views/learning/WrongQuestions.vue)、[SpeakingTool](../backend/src/main/java/demo16/backend/function/SpeakingTool.java)、[真实文本评价](evidence/p1-2026-11-10/speaking-http.json) |

聊天父页从基线约 1617 行拆到 373 行，首页从约 1069 行拆到 384 行。职责和行为回归是拆分依据，行数本身不作为效果指标。样式移入分别限制在 `.chat-page`、`.home-page` 内的样式文件。

## 2. 自动检查与覆盖边界

本机运行环境：Windows、JDK 17.0.19、Maven 3.9.16、Node 22.23.2。MySQL 使用 `studyhelper_p0_20261109` 隔离库，账号和初始画像是明确标记的合成数据。测试不清理主库，也不重新运行初始化脚本。

最终统计以 [validation.json](evidence/p1-2026-11-10/validation.json) 为准：

| 检查 | 命令 | 结果 |
| --- | --- | --- |
| 后端完整回归 | `mvn -Dmaven.repo.local=C:/Users/Justin/.m2/repository test`，显式启用 `P0_DB_TESTS=true`、`P1_DB_TESTS=true` | 162 项中 159 项执行通过，3 项跳过，零失败；包含实际 MySQL 集成。跳过的是 P0 live、P1 performance、P1 vision，真实模型单独运行的记录另列 |
| 后端打包 | `mvn -Dmaven.repo.local=C:/Users/Justin/.m2/repository -DskipTests package` | 成功；完整测试独立执行 |
| 锁文件安装 | `npm ci --no-audit --no-fund` | 382 packages 安装成功；未使用 `legacy-peer-deps` |
| 前端测试 | `npm test` | 8 个文件、38 项通过；包括 Markdown、SSE 帧、自动重试/停止、拆分后的引用组件、计划确认/失败/保存和语音文字降级 |
| lint | `npm run lint` | 0 errors / 6 warnings；包含经过 DOMPurify 的 `v-html` 警告和已有未使用变量警告 |
| 类型检查 | `npm run typecheck` | TS utils/composables 与新增 Vue 检查通过，范围见下文 |
| 生产构建 | `npm run build` | 成功，路由继续异步导入，Element Plus 按需引入 |
| diff 与敏感值扫描 | `git diff --check`；本机已知密钥/合成账号凭证匹配扫描 | 具体结果见 validation；扫描只输出路径和标签，不导出秘密值 |

主要新增回归：

- `P1DatabaseIntegrationTest`：并发只保存一轮、失败恢复不重复用户消息、写结果复用、未知写操作拒绝重写、草稿重复确认、真实/缺失学情依据、默认会话长度与过长输入。
- `ChatCancellationTest`、`ModelCancellationTest`：本人/他人停止、普通降级请求停止、执行器拒绝后的清理、停止真正取消 Reactor 订阅、回答已持久化后取消不重复保存部分历史。
- `ChatControllerStreamingTest`：实际 SSE 文本帧、参数错误事件、预检查冲突的 JSON 协议。
- `SpeakingToolTest`、`SpeakingEvaluationTest`：无依据发音分丢弃，缺字段/越界/小数/模型失败均不编分，客户端评分不影响画像，持久化失败可见。
- `QuestionImageValidatorTest`、`WrongQuestionPracticeServiceTest`：伪装格式/坏图/大小与尺寸，以及未知知识点不伪造掌握度变化。

### 类型检查的实际范围

保留现有 TypeScript 7.0.2、Vue rc 与 overrides。`vue-tsc@3.3.14` 依赖的 Volar 不支持 TS7 的编译器内部接口，因此新增固定 alias `typescript-vue -> typescript@5.9.3`，仅供 `scripts/typecheck-vue.cjs` 运行 Vue 检查，原有 `tsc` 仍用 TS7。锁文件安装有 Volar 的可选 peer `<7` 警告；安装、两套检查和构建均已实测。

`tsconfig.vue.json` 设置 `strict=true`、`strictTemplates=true`，仍保留 `noImplicitAny=false`、`checkJs=false`。聊天与计划父页、聊天/计划 store、新业务组件通过 `@ts-check` 和 JSDoc 开启脚本检查。首页、学习任务和错题页进入 Vue 检查范围，但未一次性给其所有 JS 脚本加检查；口语页用行为测试覆盖。画像 API 当前/历史响应有明确声明，诊断其他接口暂为 `unknown`。**这不是全站严格类型检查。**

### 构建与加载

[build-size.json](evidence/p1-2026-11-10/build-size.json) 按实际文件统计字节与标准 gzip，包含 SHA256：入口 JS 6462 B（gzip 2667 B）、首页路由 JS 14740 B（gzip 5415 B）、聊天路由 JS 23780 B（gzip 10039 B）。全体 dist 3859703 B（约 3.86 MB），包含图片等静态资源，不能把入口大小当作首次总下载量。Vite 打印的压缩数值与标准 gzip 可能略有差别。

源码路由的动态导入、vendor 拆包和组件按需引入保留；当前 Chrome 启动失败，未测得页面实际请求瀑布、冷启动时间或手机布局，不能声称实际加载速度提升。

## 3. 真实性能对照

模型 `deepseek-v4-flash`，`thinking=false`，固定 system prompt 和 4 个相同问题；无工具调用，要求两句话回答。优化前在原来的“决策后再次生成”实现上采集，优化后在复用正文实现上采集；当前脚本的 `P1_VARIANT` 仅用于证据命名，复测 before 需要对应旧实现，不能只改变量冒充旧路径。

| 口径 | 优化前（n=4） | 优化后（n=4） |
| --- | ---: | ---: |
| 每题模型调用次数 | 2 | 1 |
| 首个可见正文 P50 | 3219.5 ms | 1605 ms |
| 首个可见正文 P95 | 3475 ms | 2098 ms |
| 总耗时 P50 | 3219.5 ms | 1605 ms |
| 总耗时 P95 | 3475 ms | 2098 ms |

P50 为中位两项平均，P95 用 nearest-rank。原始输入、输出、每次调用耗时均保留在 [before](evidence/p1-2026-11-10/performance-before.json) 与 [after](evidence/p1-2026-11-10/performance-after.json)。这是小样本烟测，网络和输出长度都会影响结果，未计算总体成本节省或 token 费用。

保留 P0 的**完整输出安全审核后分片发送**，因此首个可见正文与完成耗时接近；这不是模型原始 token 的即时透传。工具场景实际耗时与调用数另见 http-flow 的 `timings`；工具内部模型调用也纳入 `modelCalls/modelCallMs`，`decisionCallMs` 只计编排决策。

## 4. 真实业务流程与故障记录

### 个性化与图片学习

[http-flow.json](evidence/p1-2026-11-10/http-flow.json) 的 `completedAt` 标记该次真实请求链完成：

1. 伪 PNG 拒绝且不落库。清晰合成图片一次真实识别成功，返回题干和四选项，标准答案、知识点、难度、解析均为空。
2. 人工核对草稿后确认保存，重复提交返回同一题 #39，wrongCount 不增加；仍为 MANUAL，直接请求可信原题练习被拒。
3. 他人讲解被拒；本人真实模型讲解、生成带 practiceId 的同类题、服务端批改、重复批改回放及复习记录核对成功。
4. 此图片未关联知识点，`masteryDelta=[]`；只能说明批改记录已保存，不能声称掌握度提高。后续修订补充明确说明，旧证据中的原始措辞保留。
5. 相同问题在已有真实持久化学情的 demo 与无画像的 blank 账号下分别回答：demo 引用语法 42/100、虚拟语气掌握度 36% 等，blank 明确缺少学情并建议诊断。初始画像是合成数据，回答、检索和后续写入是实际请求。
6. 上述建议没有自动保存计划；脚本另行发起明确保存动作，得到计划 #3，并保存上一计划 #2 及任务依据。计划页确认/取消/失败由组件交互回归覆盖，真实浏览器点击尚未完成。

普通请求对已完成 SSE 的重放不新增历史，引用/工具/耗时 metadata 保留；最终构建的跨重启回放与本人/他人停止检查另见 [recovery-http.json](evidence/p1-2026-11-10/recovery-http.json)：历史仍为两条，参数错误用 INVALID 事件正常关闭，他人不能取消，本人取消后账本为 FAILED，活动请求已清理。早先取消到连接关闭为 36 ms，最终构建复核为 146 ms，不据单次结果宣称普遍延迟。

### 语音与文字

[speaking-http.json](evidence/p1-2026-11-10/speaking-http.json)：空回答拒绝且不写入；正常英文文本真实评价返回 77 分，数据库学习记录 #32 也是 77 分；请求伪造的三个 100 分字段未采用。`assessmentScope=TRANSCRIPT_ONLY`、`pronunciation=null`、未伪造录音时长/语速，题数为空。语音不可用的文字输入、评价降级和保存失败后的重试有 Vue DOM 组件测试，尚无当前真实浏览器兼容性结果。

### 视觉四样本未完成

固定合成 PNG：`vision-samples/{clear,blurred,rotated,no-question}.png`，均无印刷标准答案。`vision-raw.json` 保留直接真实模型失败，`vision-http.json` 保留后续 HTTP 重试（blurred 有一次无题拒绝）；最后每类只追加一次的结果在 [vision-http-final.json](evidence/p1-2026-11-10/vision-http-final.json)，全部遇到上游容量不足。页面/接口已返回“识别服务繁忙，请稍后重试或手动录入”。

清晰图已有一次成功的完整链路证据，但四类样本整体未通过，尤其旋转图成功识别仍未验证。不得用校验器单测或清晰图单次成功替代四类效果验收，也不从这四张图推算准确率。

### 当前环境限制

- [browser-flow.json](evidence/p1-2026-11-10/browser-flow.json)：Chrome 独立测试 profile 启动后 GPU 子进程反复退出，`exit_code=-1073741790`（Windows 访问被拒），最终 `GPU process isn't usable`。正常关闭本轮创建的进程；没有禁用浏览器 sandbox。桌面 1440×1000 与手机 390×844 核对未执行成功，没有本轮页面截图。诊断摘要见 [environment.json](evidence/p1-2026-11-10/environment.json)。
- 当前 Ollama 11434 无法绑定监听；P1 HTTP 真实返回 KEYWORD 及降级原因。本轮没有冒充向量检索成功，P0 的真实向量对照证据仍在 P0 目录。
- 最后一轮测试日志中 Redis 连接不可用，画像缓存如实回退 MySQL；通过结果不代表已验证 Redis 命中或多实例缓存一致性。

## 5. 升级、兼容与复现

**部署这批代码前，须在实际目标库执行 [2026-11-10-request-idempotency.sql](../backend/sql/2026-11-10-request-idempotency.sql)。** 前置为已有 student/chat_history 及 P0 迁移；本轮只在隔离验收库执行，未修改主库 `StudyHelper`。该 SQL 创建独立 operation_request 表，可重复执行，不重建学习数据。回滚应先回退应用，再按 SQL 注释处理请求账本；删除账本会丢失去重依据。

- 普通 REST 保持 `code/message/data`，SSE 保持 phase/token/done/error 和注释心跳。业务参数错误、冲突在前端有明确状态，不自动重试为新一轮写入。
- 新前端发送 requestId；旧客户端没有时后端分配，但旧客户端自行重发且不复用 ID 时无法获得跨请求去重。sessionId 最大 32 字符；省略时从 requestId 确定性派生 32 位 ID，重试稳定。
- 新停止接口是 `POST /api/chat/requests/{requestId}/cancel`，服务端按当前学生查找，只有本人可停止。活动取消信号目前在单进程内；多实例部署需另行接入共享取消机制。
- 已完成结果回放；失败 CHAT 可恢复；写工具用同次请求和工具名复用成功结果。进程崩溃时停在 RUNNING 的未知写入保守拒绝重写，须核对业务结果，不能宣称任意故障都能自动恢复且只写一次。
- 写工具仍需原有服务端开关及用户真实确认头；本轮没有为演示打开写工具或取消诊断权限。
- 本地 `.env` 不自动注入，沿用已有 shell/IDE 环境。密钥及合成账号 token/密码只在本机环境或 ignored target；不要把它们复制进报告。

前端命令在 `frontend/demo1` 执行；后端命令在 `backend` 执行，Windows 使用 `mvnw.cmd` 或本机 Maven 路径。数据库验收额外设置隔离库的 `SPRING_DATASOURCE_URL` 与两项 DB 测试开关，不覆盖当前进程已有的 DB_PASSWORD。

可重跑入口：

- `scripts/p1_http_acceptance.py`：真实图片、学情对比与练习主流程；会为合成账号新建题目/计划/记录，运行前明确目标隔离库。
- `scripts/p1_speaking_http_acceptance.py`：真实文本模型与数据库分数核对，会新增一条合成练习记录。
- `scripts/p1_recovery_http_acceptance.py`：已完成请求回放及归属取消；依赖主流程原始证据与本机合成账号。
- `scripts/p1_vision_http_acceptance.py --attempts 1 --output vision-http-next.json`：有限次数复核四图，保留之前文件。
- `scripts/p1_browser_acceptance.mjs`：真实浏览器桌面/手机流程；当前环境受阻，待可运行浏览器环境再执行，不把脚本存在当作通过。
- `scripts/p1_collect_evidence.py`：从实际日志、有效 Surefire 报告和 dist 汇总检查/产物/源码 SHA256；排除历史已删除测试的旧 XML，不修改它们。

后续仅需补齐环境阻塞的验收：视觉四图、真实桌面与手机页面（含引用、停止、登录失效、计划确认和语音不可用）。未进入 P2 学生试用、费用评估、参赛材料更新或发布。
