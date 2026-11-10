# DeepSeek Flash 迁移与 API 验收

执行时间：2026-11-10 至 2026-11-11（Asia/Shanghai）。默认模型已统一为 `deepseek-flash`，对应本次核对的 DeepSeek-V4.1-Flash-1017。真实视觉响应中的 `model` 同样为 `deepseek-flash`。

## 实现与配置

`VisionModelClient` 统一承担图片识题、诊断 OCR、聊天文件 OCR 和作业图片 OCR。默认向 `https://api.deepseek.com/chat/completions` 发送图片的 Base64 data URL。聊天和 Agent 使用同一供应商的 `/v1/chat/completions`；两种地址均完成实际请求验证。

- `backend/src/main/resources/application.yml`：聊天和视觉默认模型均为 `deepseek-flash`。
- `backend/src/main/java/demo16/backend/config/WebClientConfig.java`：视觉独立 WebClient，配置供应商、地址、密钥和用量审计。
- `backend/src/main/java/demo16/backend/ai/client/VisionModelClient.java`：`image_url` 图片输入；识题开启 JSON 输出；默认 `thinking.type=disabled`；60 秒超时。
- `backend/src/main/java/demo16/backend/service/AI/AIService.java`：图片 OCR 使用同一视觉客户端，先校验真实 PNG/JPEG 内容、5MB 大小和像素范围。
- `backend/src/main/java/demo16/backend/service/impl/ChatServiceImpl.java`：文件无法读取时明确失败，在生成回答及保存消息之前停止。诊断入口同样拒绝以空文件内容继续诊断。

环境变量模板为 `backend/.env.example`：

```dotenv
DEEPSEEK_API_KEY=填写本机密钥
DEEPSEEK_MODEL=deepseek-flash
VISION_PROVIDER=deepseek
VISION_API_URL=https://api.deepseek.com
VISION_MODEL=deepseek-flash
VISION_TIMEOUT_SECONDS=60
VISION_THINKING_ENABLED=false
```

`VISION_API_KEY` 未设置时复用 `ai.deepseek.api-key`；需要独立视觉密钥时才设置，避免导出空值覆盖回退。后端不会自动加载 `.env`，须通过启动 shell、IDE 或部署环境注入。原 `GLM_API_URL`、`GLM_VISION_MODEL`、`ZHIPU_API_KEY` 不再控制默认视觉链路。模板仍提供显式切回智谱的方法，失败时不会自动切换供应商或用人工文字冒充 OCR 成功。

识题结果仍是 `UNVERIFIED_DRAFT`，无印刷答案时保留 `correctAnswer=null`。确认或保存 OCR 草稿不会把答案变成原题的可信判分依据。浏览器语音转写、朗读保持 Web Speech 的原有实现。

## 受影响接口

前端业务路由保持兼容，变化发生在后端的模型调用及图片读取失败处理。

| 路径 | 实际验证的链路 |
| --- | --- |
| `POST /api/wrong-questions/recognize` | 图片 → 可编辑草稿；识别不落库；未知答案保持未知 |
| `POST /api/diagonsis/uploadfile` | 图片 OCR → 学情诊断 → 画像与诊断历史保存 |
| `POST /api/chat/upload` | 图片 OCR → 学情诊断 → 诊断消息和历史保存 |
| `POST /api/chat/upload-file` | 图片 OCR → 普通聊天 → 本人会话保存，画像不变 |
| `POST /api/plan/verify-submission` | 图片 OCR → 作业评估 → 完成时保存学习记录 |
| `POST /api/chat/send` | Flash 文字回答与重复请求恢复 |
| `POST /api/chat/send/stream` | Flash 流式回答；token、done 与持久化内容一致 |

## 自动回归

后端执行 `mvn package`，启用隔离库的 `P0_DB_TESTS=true`、`P1_DB_TESTS=true`：**217 项通过，0 失败，0 错误，5 项按环境条件跳过**。其中包括 MySQL、Redis 集成回归。本轮另行启用真实视觉测试，2 个方法通过，覆盖 4 张识题图片和 1 次纯 OCR。

迁移定向覆盖共 42 项，包含在上述后端回归中：

| 测试类 | 数量 | 重点 |
| --- | ---: | --- |
| `VisionModelClientTest` | 7 | 图片协议、JSON、思考开关、截断/无效内容、429、超时取消、显式供应商切换 |
| `VisionConfigurationTest` | 3 | 实际 YAML、DeepSeek 密钥回退、独立密钥、`/v1/` 基址、智谱覆盖 |
| `VisionUploadRoutesTest` | 24 | 真实控制器/业务/视觉客户端连接，外部响应与持久层模拟；五入口 PNG/JPEG、身份覆盖、伪图片、429、空 OCR 和失败不写入 |
| `QuestionImageValidatorTest` | 2 | 图片解码、格式伪造、损坏、空图、大小限制 |
| `DiagnosisFailureSafetyTest` | 4 | OCR 接入、模型失败、不合法评分保护及未评估能力保留 |
| `ChatControllerSecurityTest` | 2 | 上传身份取自当前用户，会话查询归属 |

前端：**8 个测试文件、38 项通过**；lint **0 错误、6 条现有警告**；`npm run typecheck` 和 `npm run build` 通过。类型检查包含项目当前配置的 `tsc` 与 Vue 检查器，覆盖范围及严格程度仍受现有配置约束。没有修改前端业务代码。

详细套件数量、基线 Git 提交、脏工作区声明及检查结果见 [validation.json](evidence/deepseek-flash-api-2026-11-10/validation.json)。本次未执行新的全站浏览器、语音或性能评测；自动回归中跳过的其他真实模型/性能套件不计为通过。

## 真实模型与 HTTP 验收

所有业务写入均在 `studyhelper_p0_*` 隔离库的既有合成账号中执行，未使用真实学生材料。输入图片与 SHA-256 见 [fixtures.json](evidence/deepseek-flash-api-2026-11-10/fixtures.json)；原始用量及模型响应见 [vision-raw.json](evidence/deepseek-flash-api-2026-11-10/vision-raw.json) 和 [ocr-raw.json](evidence/deepseek-flash-api-2026-11-10/ocr-raw.json)。

| 真实视觉样本 | 结果 | 单次耗时 |
| --- | --- | ---: |
| 清晰题目 | 正确题干、四选项，答案未知 | 2334ms |
| 严重模糊 | 明确拒绝识别 | 1279ms |
| 旋转题目 | 正确题干、四选项，答案未知 | 756ms |
| 无题图片 | 明确拒绝识别 | 1051ms |
| 诊断用纯 OCR | 保留可见题干和四选项 | 987ms |

以上 5 次真实调用均为 HTTP 200，响应模型为 `deepseek-flash`，供应商返回了 token usage。它们是固定合成样本的基础验证，不代表大规模 OCR 准确率或长期稳定性。

运行中的后端进一步完成 **20 个不同 API 场景**；按每项最新结果，**20/20 通过**。有效记录包括 111 次 JSON HTTP 请求和 1 次完整 SSE，会话首个可见 token 约 2884ms。这是单样本耗时，不是性能统计。

API 验收同时核对：七条 AI 入口未登录返回 401；五个图片入口拒绝伪图片且持久化状态不变；清晰/旋转/JPEG 识题和无题拒绝；识别不入库；草稿保存去重；他人错题不可读；未经验证的原题不能判分；同类题生成、服务端判分和重放；两条诊断上传的历史保存；未评估的听力/口语保持原值；聊天上传不会触发诊断；作业完成记录入库；REST 重放及 SSE 持久化一致。

汇总见 [api-summary.json](evidence/deepseek-flash-api-2026-11-10/api-summary.json)，完整输入、实际输出和耗时见 [api-flow.json](evidence/deepseek-flash-api-2026-11-10/api-flow.json) 与 [api-flow-recheck.json](evidence/deepseek-flash-api-2026-11-10/api-flow-recheck.json)。

初始失败记录全部保留：

1. 第一版 HTTP 脚本使用了未设置的 `urllib Request.method` 属性，导致返回后的记录逻辑失败。此轮属于验收脚本错误，不作为 API 失败或通过证据，见 [api-flow-run1-harness-error.json](evidence/deepseek-flash-api-2026-11-10/api-flow-run1-harness-error.json)。
2. 修正脚本后的完整运行有 18 项通过、2 项未通过：清晰图片将 3 个下划线输出为 4 个，逐字比较失败，其依赖的保存链路也未执行。之后只统一空白和填空下划线长度，题干文字及四选项仍严格核对；只复验这两项，均通过。原始草稿保留，没有修改模型输出或填入人工 OCR 结果。

429、超时、截断和无效模型输出由自动回归模拟，未主动制造真实供应商限流。OCR 失败时诊断与聊天均停止后续生成，作业验收返回 `completed=false`，不会记为已完成。

## 复现与限制

先按后端模板注入本机环境，构建并启动后端。真实模型测试须使用新的证据目录，准备 `vision-samples/` 中的固定图片后运行：

```powershell
$env:ACCEPTANCE_OUTPUT_DIR='填写新的证据目录绝对路径'
$env:P1_VISION_TESTS='true'
.\mvnw.cmd '-Dtest=P1VisionAcceptanceTest' test
```

HTTP 脚本 `backend/scripts/deepseek_flash_http_acceptance.py` 仅面向本地 8080、已有隔离库配置 `target/p0-database.json` 和合成账号 `target/p0-session.json`，不能直接针对生产账号执行。启动实例必须连接同一隔离库；如更换 JWT 密钥，先刷新合成账号令牌。测试包含持久化写入和真实模型调用。可用 `--only` 与 `--output` 复验指定场景，并保留旧记录。

源文件哈希与配置摘要见 [sources.json](evidence/deepseek-flash-api-2026-11-10/sources.json)。测试使用未提交的当前工作区，不能只凭基线 Git 提交恢复本次版本。日志及本机凭据仅留在被忽略的 `backend/target/`，证据中不含登录令牌和密钥。

本次调用成功说明当前密钥与模型可用，不承诺余额、未来限流或供应商稳定性。DeepSeek 图片和文字 token 均计费；此前 GLM 的 429 不能据此判定为收费变化。能力与计费依据为 [DeepSeek 视觉文档](https://api-docs.deepseek.com/zh-cn/guides/vision/) 和 [官方价格页](https://api-docs.deepseek.com/zh-cn/quick_start/pricing/)。
