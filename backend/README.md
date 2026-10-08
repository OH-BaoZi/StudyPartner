# AI 伴学助手（StudyHelper）

> 面向备考四六级大学生的个性化 AI 学习平台。
> 通过对话式学情诊断建立六维能力画像，据此生成自适应学习计划，并在练习后提供**引导式（而非直接给答案）**的错题答疑与反思更新。

**赛道**：第九届"传智杯"全国大学生数智创新与 AI 应用大赛 · AI WEB 网页开发挑战赛

---

## 一、项目定位

**一句话**：为备考四六级的大学生，提供一位**记得你弱点**的 AI 学习助手。

解决的真实问题：

| 痛点 | 本项目的做法 |
| :--- | :--- |
| 没人教 | 对话式诊断 + AI 学习计划 |
| 自学没方向 | 六维画像 + 知识图谱掌握度可视化 |
| 做完题不知为什么错 | 引导式答疑：AI **不直接给答案**，通过提问引导自己推导 |
| 学了记不住 / 越学越盲目 | 学习反思循环：每轮学习后自动更新画像并调整下一轮计划 |

---

## 二、核心能力（差异化）

1. **对话式学情诊断** —— 3–5 轮问答生成六维能力画像，而非让用户填表
2. **自适应学习计划** —— 计划依据画像与薄弱项生成，并可随学习情况重新调整
3. **苏格拉底式引导答疑** —— 明确"不给答案只提问"，这是与通用 AI 聊天工具的核心区别
4. **知识图谱掌握度可视化** —— 薄弱知识点红色高亮、已掌握绿色，一眼看出知识结构
5. **反思循环（Agent 特性）** —— 学习记录 → 画像更新 → 下一轮计划调整，越用越贴合
6. **真实题库** —— 212 道真题 + 28 套听力材料

---

## 三、技术架构

### 后端

| 项 | 说明 |
| :--- | :--- |
| 框架 | Spring Boot |
| 数据库 | MySQL |
| 缓存 | Redis |
| 向量检索 | 本地内存向量库（默认）或 Milvus + Embedding（SiliconFlow `BAAI/bge-small-zh-v1.5`）+ 关键词检索回退 |
| 大模型 | DeepSeek（对话/生成）、GLM-4V（视觉） |
| 鉴权 | JWT + 拦截器 |
| 接口规模 | 7 个 Controller，约 97 个 API |

模块划分：

```
agent/        意图路由与工具分发（FunctionDispatcher）
function/     工具集（词汇/阅读/听力/语法/口语）
service/AI/   AIService、AiService4Diagnosis、KnowledgeGraphAI
service/RAG/  RAGService、VectorService、EmbeddingService
service/impl/ 业务实现（诊断/计划/学习/知识图谱/激励/反思）
controller/   REST 接口
```

### 前端

| 项 | 说明 |
| :--- | :--- |
| 框架 | Vue 3（Composition API） |
| 构建 | Vite |
| 状态管理 | Pinia |
| 路由 | Vue Router |
| UI | Element Plus |
| 小程序端 | uni-app（同一套 Vue 逻辑，可编译至微信小程序 / H5） |

页面覆盖：登录注册、首页工作台、学情诊断（对话式 + 结果六维雷达图）、学习计划（总览/详情/调整）、学习任务、单词/听力/语法/阅读/口语/写作/翻译、知识图谱、学习报告、个人中心。

---

## 四、目录结构

```
StudyHelper/
├── backend/                     # Spring Boot 后端
│   ├── src/main/java/demo16/backend/
│   ├── src/main/resources/
│   │   ├── mapper/              # MyBatis XML
│   │   └── data/                # 题库种子数据
│   ├── docker-compose.yml       # Milvus（etcd + minio + standalone）
│   └── pom.xml
├── src/                         # （本地）小程序端 uni-app 工程
└── studyhelper.sql              # 数据库初始化脚本
```

---

## 五、环境配置说明

### 前置依赖

| 依赖 | 版本要求 | 说明 |
| :--- | :--- | :--- |
| JDK | 17+ | 已在 JDK 17 验证 |
| Maven | 3.8+ | |
| MySQL | 8.0+ | |
| Redis | 6.0+ | |
| Node.js | 18+ | 前端构建 |
| Docker | 可选 | 仅用于启动 Milvus；未启用时 RAG 自动回退关键词检索 |

### 1. 初始化数据库

```bash
mysql -u root -p -e "CREATE DATABASE StudyHelper DEFAULT CHARSET utf8mb4;"
mysql -u root -p StudyHelper < studyhelper.sql
```

### 2. 配置后端

编辑 `backend/src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/StudyHelper?useUnicode=true&characterEncoding=utf8&useSSL=false
    username: <你的用户名>
    password: <你的密码>
  data:
    redis:
      host: localhost
      port: 6379

  # 大模型 API Key（必填，否则 AI 相关接口不可用）
deepseek:
  api-key: <你的 DeepSeek API Key>
```

必须通过环境变量提供不少于 32 字节的 `JWT_SECRET`；后端缺失该值时会拒绝启动。跨域来源通过 `CORS_ORIGINS` 配置，生产环境不要使用通配符。

RAG 默认采用 `VECTOR_STORE=local`，不依赖 Docker；Embedding 可用时执行本地向量检索与关键词 RRF 融合，不可用时自动降级为关键词检索。若需切换 Milvus，设置 `VECTOR_STORE=milvus`、`MILVUS_AUTO_INIT=true` 和 Milvus 连接参数。

### 3. 启动后端

```bash
cd backend
mvn spring-boot:run
```

默认端口 `8080`。验证：`curl http://localhost:8080/api/knowledge-graph/stats`

### 4. （可选）启动 Milvus 向量库

```bash
cd backend
docker compose up -d
```

启动后把 `application.yml` 的 `milvus.auto-init` 改为 `true`。

### 5. 启动前端

```bash
cd frontend/demo1
npm install
npm run dev
```

访问 `http://localhost:5173`。

Vite 已配置代理，前端 `/api` 与 `/audio` 请求自动转发到 `http://localhost:8080`，**本地无需额外配置跨域**。

### 6. 部署形态说明（前端构建产物与听力音频不入库）

本项目的部署形态是**单一 JAR**：前端构建产物拷贝进 Spring Boot 的 `resources/static/`，由后端一并提供，配合 `SpaForwardFilter` 支持前端路由。

因此仓库中**不包含**以下内容（已列入 `.gitignore`），克隆后需自行生成：

| 排除项 | 原因 | 如何获得 |
| :--- | :--- | :--- |
| `src/main/resources/static/assets/`、`index.html`、`favicon.ico` | 前端构建产物，不应入库 | 见下方命令 |
| `src/main/resources/static/audio/` | 111 MB 真题听力音频，体积过大且属版权素材 | 自行准备（本项目本地演示已含 28 套） |

**生成前端构建产物：**

```bash
cd frontend/demo1
npm install
npm run build
# 将 dist 内容拷贝到后端 static 目录
# Windows:
xcopy /E /Y dist\* ..\..\backend\src\main\resources\static\
# macOS / Linux:
cp -r dist/* ../../backend/src/main/resources/static/
```

**听力音频**：放入 `src/main/resources/static/audio/cet4/`，命名为 `<年份套次>_听力.mp3`（例如 `CET4_2023年6月_第1套_听力.mp3`）。缺少音频时，听力模块会因取不到文件而无法播放，**其余主流程不受影响**。

---

## 七、复现指南（5 分钟跑通主流程）

1. 按第五节启动 MySQL、Redis、后端、前端
2. 打开 `http://localhost:5173`，注册一个账号并登录
3. 进入**学情诊断**，完成 3–5 轮对话 → 查看六维雷达图
4. 进入**学习计划**，生成计划，查看今日任务
5. 进入**练习**完成一道题 → 查看 AI 评分与解析
6. 在错题后点击**让老师引导我**，观察 AI 以提问方式引导，而非直接给出答案
7. 返回**我的 → 知识图谱**，查看知识点掌握度着色
8. 完成一轮学习后回到计划页，使用**让 AI 重新调整计划**，观察画像变化对计划的驱动

---

## 八、开发过程与 AI 协同

本项目开发过程保留完整细粒度提交历史，并在 `docs/ai-sessions/` 记录每一轮与 AI 的核心协作：

- 每份记录包含**关键 Prompt 原文**、AI 给出的建议、以及**开发者本人的采纳与取舍判断**
- 提交历史与协同记录一一对应，可用于还原开发过程

---

## 九、已知限制

- 默认本地向量检索依赖可用的 Embedding 服务；未配置 Embedding 时会降级为关键词检索
- 口语/写作/翻译模块的部分能力为占位实现，主流程（诊断→计划→练习→答疑→图谱）已完整可用
- 学习建议由大模型生成，仅供参考，请以教材为准

---

## 十、许可

本项目为参赛作品，仅用于赛事评审。
