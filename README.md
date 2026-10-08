# StudyHelper（AI 伴学助手）

面向四六级备考的个性化 AI 学习平台，提供学情诊断、学习计划、任务练习、知识掌握度分析、RAG 资料检索和引导式答疑。

## 产品概览

| 首页 · 学习概览 | AI 学伴 · Agent 对话 |
| --- | --- |
| ![首页](docs/screenshots/dashboard.png) | ![AI 对话](docs/screenshots/chat-agent.png) |

核心体验：AI 学伴以苏格拉底式引导教学（不给答案、给思路），回答基于 RAG 检索并标注引用来源，工具调用过程（检索/画像/批改）实时可视化，支持语音朗读回答与语音输入提问。

## 核心功能

- **学情诊断**：对话式动态分析学生水平，构建六维能力画像（词汇/语法/阅读/听力/写作/口语）
- **个性化学习计划**：画像驱动的长期目标 → 周里程碑 → 每日任务，支持 AI 调整
- **八大训练模块**：背单词（SM-2 间隔重复）/ 听力 / 口语 / 阅读 / 语法 / 写作 / 翻译 / 错题本
- **记忆闭环**：答错自动入库错题本并回写掌握度，跨会话记忆让 AI "越用越懂你"
- **主动引导**：每日到期复习（单词 + 错题）主动提醒，学习中心直达

## AI 技术架构亮点

- **Agent 编排**：自研 ReAct 循环（DeepSeek Function Calling），10 个注册工具（检索/画像/掌握度/出题/批改/计划等），最多 5 轮自主决策；四道护栏——工具白名单、参数校验、服务端身份强制覆盖、重复调用去重；工具调用轨迹（耗时/成败/命中数）全量透出到前端，并统计平均轮次、平均响应时延与标注探针的工具选择准确率
- **RAG 混合检索**：向量语义检索 + 关键词检索双路召回，RRF（Reciprocal Rank Fusion）融合排序，引用编号跨轮连续并随回答标注来源；Embedding 不可用时自动降级关键词检索，两级都未命中再兜底热门资料，检索模式全程对用户可见
- **多模态**：拍照录错题（GLM-4V 视觉 OCR 结构化识别）、听力真题音频播放、语音输入提问与回答朗读（浏览器 Web Speech，能力检测优雅降级）
- **输出稳定可控**：JSON 模式 + Few-shot 约束 + 容错解析三层保障；LLM 调用失败自动重试与降级兜底；SSE 流式输出，用户停止时同步取消上游生成并保存部分回答
- **AI 安全**：三层防护——输入敏感词分级拦截、提示词注入检测（越狱/越权/套取系统提示词）、输出净化（防堆栈/密钥泄露）；写操作默认关闭，需用户二次确认
- **可解释性**：引用来源卡片（可溯源至教材）、"AI 的思考步骤"过程展示、记忆注入提示（本次结合了哪些学情）

## 社会价值

- **教育公平**：把"一对一学伴"式的个性化辅导，带给缺乏辅导资源的备考学生——AI 记住每个学生的薄弱点，按遗忘曲线主动安排复习，而不是千篇一律的题海
- **学习方法论**：坚持苏格拉底式引导而非直接给答案，避免 AI 沦为"抄作业工具"，引导学生自己推导结论
- **数据素养**：学习报告与掌握度可视化让学生"看见"自己的进步轨迹，形成正向反馈

## 商业潜力

- **目标市场**：全国四六级年报考人次超千万，备考工具是语言学习赛道中付费意愿最强的场景之一
- **商业模式**：免费基础训练 + 会员订阅（无限 AI 对话/深度诊断报告/真人批改升级）+ B 端输出（院校/机构的学情看板与内容管理，SaaS 按坐席订阅）
- **数据壁垒**：掌握度画像与错题知识图谱随使用持续加深，形成"越用越准"的个性化数据资产，构成迁移成本
- **扩展路径**：四六级为尖刀场景，可横向复制到考研英语、日语能力考等标准化考试品类

## 项目状态

- 参赛方向：AI Web 网页开发
- 后端：Spring Boot 3、MyBatis-Plus、MySQL、Redis、JWT
- AI 能力：DeepSeek 对话与 Agent、Embedding/RAG、Milvus（可选）
- Web 前端：Vue 3、Vite、Pinia、Element Plus
- 小程序端：uni-app

## 技术架构

```text
frontend/demo1/                 Vue 3 Web 前端
frontend/frontend-miniapp/      uni-app 小程序/H5 前端
backend/src/main/java/
  controller/                   REST 接口层
  application/                 应用服务层
  service/                     业务与领域服务
  agent/                       Agent 编排、工具注册与调用保护
  ai/                          AI 模型客户端与提示词上下文
  service/RAG/                 混合检索（向量+关键词 RRF 融合）与多级回退
  mapper/                      MyBatis 持久化层
backend/src/main/resources/    配置、Mapper XML、题库种子数据
```

请求身份统一由 JWT Token 解析为当前登录用户，再进入应用服务；客户端不应通过 `studentId` 覆盖当前用户身份。Agent 写操作默认关闭，并受到工具白名单、身份覆盖和用户确认三层保护。

## 目录说明

- `backend/`：Spring Boot 后端服务
- `frontend/demo1/`：Vue Web 前端
- `frontend/frontend-miniapp/`：uni-app 小程序端
- `ppt/`：演示文稿生成脚本
- `backend/docker-compose.yml`：可选 Milvus 依赖

## 环境要求

- JDK 17+
- Maven 3.8+
- Node.js 18+
- MySQL 8+
- Redis 6+
- Docker Desktop（可选，用于 Milvus）

## 配置环境变量

不要把真实密钥提交到 Git。复制模板并按本机环境填写：

```powershell
Copy-Item backend/.env.example backend/.env
Copy-Item frontend/demo1/.env.example frontend/demo1/.env.development
```

Spring Boot 启动前需要将变量注入当前 shell，或使用 IDE/Docker 的环境变量配置。模板见：

- `backend/.env.example`
- `frontend/demo1/.env.example`
- `frontend/frontend-miniapp/.env.example`

关键变量包括数据库、JWT、CORS、DeepSeek、视觉模型和 Embedding 服务配置。`JWT_SECRET` 必须提供至少 32 字节的随机值，否则后端拒绝启动；`CORS_ORIGINS` 使用逗号分隔可信前端来源。`EMBEDDING_DIMENSION` 必须与向量模型和向量库集合维度一致，当前默认值为 `384`。

RAG 默认使用 `VECTOR_STORE=local` 的内存向量库；Embedding Key 未配置或服务不可用时自动降级为关键词检索。生产环境切换 Milvus 时设置 `VECTOR_STORE=milvus`、`MILVUS_AUTO_INIT=true` 及对应连接参数，无需修改 YAML。

## 启动后端

```powershell
cd backend
./mvnw.cmd spring-boot:run
```

如果系统已安装 Maven，也可以执行：

```powershell
mvn spring-boot:run
```

默认服务端口为 `8080`。MySQL 和 Redis 必须先启动；Milvus 未启动时，RAG 使用关键词检索回退能力。

登录后可访问以下 Agent 诊断接口：

- `GET /api/agent/metrics`：运行次数、成功率、平均调用轮次、平均响应时延、工具选择准确率
- `POST /api/agent/probe?message=...&expectedTool=search_materials`：执行带期望工具标签的探针；只有传入 `expectedTool` 的样本才计入准确率，并以首个工具是否命中标签为准

这些接口已纳入 JWT 鉴权，不属于公开白名单。

## 启动 Web 前端

```powershell
cd frontend/demo1
npm install
npm run dev
```

## 启动小程序端

```powershell
cd frontend/frontend-miniapp
npm install
npm run dev:h5
```

微信小程序构建请使用 HBuilderX 或 uni-app 对应构建命令，并根据环境模板配置后端地址。

## 测试与构建

```powershell
cd backend
./mvnw.cmd test
./mvnw.cmd -DskipTests package
```

前端构建：

```powershell
cd frontend/demo1
npm run build
```

## Git 提交规范

- 保留真实开发过程中的提交，不提交 `target/`、`node_modules/`、`dist/`、本地密钥和运行数据。
- 功能、修复、文档和配置尽量使用独立提交。
- 提交前检查 `git status` 和 `git diff --cached`。
- 参赛提交应使用公开 Gitee 仓库或向评审提供访问权限。

## 团队信息

- 项目名称：StudyHelper（AI 伴学助手）
- 参赛团队：请在提交作品前补充真实团队名称、成员姓名、学校/联系方式等赛事要求信息。
- 代码仓库：`https://gitee.com/iwillfevery1/StudyHelper`

## 许可证与素材说明

题库、听力音频和第三方模型服务请遵守对应授权、服务条款和赛事规则。仓库默认忽略本地音频、上传文件、运行数据和构建产物。
