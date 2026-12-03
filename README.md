# 伴学助手（StudyHelper）

面向大学英语四六级备考的个性化 AI 学伴，连接学情诊断、学习计划、引导式答疑、练习批改、错题复习与学情反馈。

- **Gitee 仓库**：[StudyHelper](https://gitee.com/iwillfevery1/StudyHelper)
- **本次交付分支**：`submission/local-final`（克隆时请明确选择此分支）
- **完整环境说明**：[环境配置.md](环境配置.md)
- **配置模板**：[Docker](.env.example) · [后端](backend/.env.example) · [前端](frontend/demo1/.env.example)
- 文档核对日期：2026-11-14，功能说明以当前分支源码为准。

## 项目介绍

备考者往往缺少明确的学习方向、针对性的答疑和可追溯的练习反馈。本项目围绕以下流程提供 Web 学习工作台：

```text
学情诊断 → 个性化计划 → 引导式答疑与练习 → 服务端批改
    ↑                                          ↓
下一轮安排 ← 反思审核 ← 错题、知识点掌握度与画像更新
```

| 模块 | 主要能力 |
| --- | --- |
| 学情诊断 | 对话与材料辅助诊断、六维能力画像；自述诊断不等同标准化考试 |
| 学习计划 | 根据学情生成安排，展示任务与推荐依据，支持查看和调整 |
| AI 学伴 | Function Calling 工具编排、SSE 流式输出、资料引用、取消生成 |
| 专项练习 | 词汇、语法、阅读、听力、口语、写作和翻译入口及反馈 |
| 错题复习 | 错题归档、服务端可信重练、同类题练习、听力材料关联 |
| 学情可视化 | 能力图谱、知识点掌握度、学习报告和学习记录同步 |
| 多模态辅助 | 图片识题草稿、浏览器语音转写与朗读；无语音时保留文字交互 |

答疑强调引导思考，判分和解析依具体练习场景提供。图片识别结果需要核对，不能直接作为可信判分依据；基于转写文本的口语反馈不代表声学发音评分。画像与掌握度变化不代表考试成绩已经提高。

## 技术架构

```mermaid
flowchart TD
    Web[Vue Web：页面 / Pinia / Router] -->|JWT · REST / SSE| API[Spring Boot Controller]
    API --> Business[应用服务：诊断 / 计划 / 练习 / 反馈]
    API --> Agent[AgentOrchestrator：Function Calling]
    Agent --> Tools[业务工具与服务端权限校验]
    Business --> Persistence[MyBatis 接口与 XML]
    Tools --> Persistence
    Persistence --> DB[(MySQL)]
    Business --> Cache[(Redis)]
    Agent --> Model[DeepSeek：对话与生成]
    Tools --> RAG[RAG：Embedding / 关键词检索]
    RAG --> Vector[本地向量库 / 可选 Milvus]
    API --> Vision[视觉模型：可编辑识题草稿]
```

| 层次 | 技术 |
| --- | --- |
| Web 前端 | Vue Composition API（当前依赖使用 `rc`）、Vite、Vue Router、Pinia、Element Plus |
| 后端 | Java 17 目标版本、Spring Boot **3.5.16**、MyBatis XML、Bean Validation |
| 数据与身份 | MySQL 8+、Redis 6+、JWT 与服务端资源归属校验 |
| AI 与检索 | DeepSeek（默认模型名 `deepseek-flash`）、Function Calling、SSE、Embedding、本地向量库 / Milvus |
| 内容处理 | DOMPurify + Marked、Apache POI、PDFBox、浏览器 Web Speech |
| 验证工具 | JUnit、Mockito、Vitest、ESLint、TypeScript、vue-tsc |

依赖以 [pom.xml](backend/pom.xml)、[package.json](frontend/demo1/package.json) 和 npm 锁文件为准。默认 `VECTOR_STORE=local`；语义检索仍需有效 Embedding，无法使用时如实降级为关键词检索。Agent 写工具需要服务端开关及用户真实确认。

## 目录结构

```text
StudyHelper/
├── README.md
├── 环境配置.md
├── Dockerfile / compose.yaml  # 应用镜像；复用既有 MySQL、Redis 与上传卷
├── .env.example               # Docker Compose 本机配置模板
├── backend/
│   ├── .env.example             # 后端环境变量模板
│   ├── pom.xml / mvnw.cmd       # 依赖与 Maven Wrapper
│   ├── sql/                    # 基础建库、听力资料登记与增量迁移
│   ├── docker-compose.yml      # 可选 Milvus，未包含 MySQL / Redis / 应用
│   └── src/
│       ├── main/java/demo16/backend/
│       │   ├── controller/     # REST / SSE 入口
│       │   ├── application/    # 应用服务
│       │   ├── service/        # 学习业务、RAG 与缓存
│       │   ├── agent/          # 模型编排与工具
│       │   ├── ai/             # 模型客户端与上下文
│       │   └── mapper/         # MyBatis 接口
│       ├── main/resources/     # YAML、Mapper XML 与资料种子
│       └── test/               # 后端回归用例
└── frontend/demo1/
    ├── .env.example
    ├── package.json / package-lock.json
    └── src/                    # 页面、组件、API、状态与 composables
```

## 安装与运行

本机源码运行需要 Git、JDK 17、Node `^22.18.0 || >=24.12.0`、MySQL 8+ 和 Redis 6+。使用应用 Docker 部署或可选 Milvus 需要 Docker Compose；Maven 使用仓库 Wrapper。

```powershell
git clone --branch submission/local-final https://gitee.com/iwillfevery1/StudyHelper.git
Set-Location StudyHelper
```

1. 按[环境配置](环境配置.md)执行 [`2026-11-16-base-schema.sql`](backend/sql/2026-11-16-base-schema.sql) 创建空库结构，再按需核对增量 SQL、登记听力资料并启动 Redis。该脚本只适用于新空库，不用于升级已有库。已有 Docker 数据库不需要重复执行。
2. 将 `backend/.env.example` 复制为本机 `backend/.env`，填写数据库凭据、至少 32 字节的 JWT 密钥及实际模型密钥。后端不会自动读取 `.env`，须按环境文档注入进程。
3. 在已注入环境变量的终端启动后端：

```powershell
Set-Location backend
.\mvnw.cmd spring-boot:run
```

4. 在另一个终端，从仓库根目录启动前端：

```powershell
Set-Location frontend/demo1
# 仅在本机配置不存在时复制
if (!(Test-Path .env)) { Copy-Item .env.example .env }
npm ci
npm run dev
```

打开 `http://localhost:5173`，后端默认 `http://localhost:8081`。注册并登录后，可依次体验诊断、计划、练习、错题与报告。聊天和 AI 生成需要实际可用的模型服务，听力播放需要对应音频。Vite 代理 `/api` 和 `/audio`，API 基址不要重复添加 `/api`。

## 检查与构建

```powershell
# backend/
.\mvnw.cmd test
.\mvnw.cmd package
```

```powershell
# frontend/demo1/
npm test
npm run lint
npm run typecheck
npm run build
```

`typecheck` 包含基础 TypeScript 检查与选定 Vue 文件检查，仍未覆盖全站严格类型检查。数据库集成和真实模型测试有独立条件，跳过的用例不算通过联调。测试、构建、真实模型与完整学习流程验收应分别报告。部署与音频说明见[环境配置](环境配置.md)。

## 团队信息

| 项目 | 信息 |
| --- | --- |
| 团队名称 | 伴学助手 |
| 团队编号 | 38239 |
| 所属院校 | 广州软件学院 |
| 参赛组别 | B组 |
| 当前人数 | 1 人 |
| 成员 | 区伟轩 |
| 分工 | 项目架构师、软件设计师、前后端开发者 |

## 使用说明与限制

- 本分支不提供完整应用的一键 Docker 部署；`backend/docker-compose.yml` 仅用于可选 Milvus。
- 题库和授权听力 MP3 需另行准备；[`2026-11-16-listening-audio.sql`](backend/sql/2026-11-16-listening-audio.sql) 只登记音频路径，不包含二进制音频，也不会伪造音频文件。
- 模型输出仅供学习参考，不以功能实现或单次数值变化宣称学习效果。
- 密钥、本机 `.env`、用户上传、数据库快照和构建产物不提交仓库。第三方模型、题库、音频和字体遵守各自授权。
