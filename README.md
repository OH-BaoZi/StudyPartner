# StudyHelper（AI 伴学助手）

面向四六级备考的个性化 AI 学习平台，提供学情诊断、学习计划、任务练习、知识掌握度分析、RAG 资料检索和引导式答疑。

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
  service/RAG/                 向量检索与关键词回退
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

关键变量包括数据库、JWT、DeepSeek、视觉模型和 Embedding 服务配置。`EMBEDDING_DIMENSION` 必须与向量模型和向量库集合维度一致，当前默认值为 `384`。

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
