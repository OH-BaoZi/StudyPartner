# StudyHelper（AI 伴学助手）

面向大学英语四六级备考的个性化 AI 学伴，连接学情诊断、计划、引导式答疑、可信练习、错题、知识点掌握度和下一轮学习建议。

2026-11-11 核对。当前版本包含 P0/P1/P2 改进及 DeepSeek Flash 迁移，各轮执行结果分别见 [P0 验收](docs/p0-acceptance.md)、[P1 验收](docs/p1-acceptance.md)、[P2 验收](docs/p2-acceptance.md)及 [DeepSeek 迁移验收](docs/deepseek-vision-2026-11-10.md)。真实学生试用尚未组织，当前 0 人；没有学习效果或实际付费证据。

本轮跨阶段回归、真实模型与学习闭环结果见 [当前项目完整测试](docs/full-test-2026-11-10.md)；视觉限流和当前浏览器验收失败均保留记录。

## 功能与边界

- 诊断与计划：展示真实画像、学习记录和推荐依据快照；生成建议、用户确认和实际保存计划分别反馈。自述诊断不等同标准化测试。
- 资料答疑：Function Calling 调用实际工具，展示操作摘要、引用、摘录与检索模式；不展示隐藏推理。
- 可信练习：重练采用服务端题目、答案、有效期和归属，覆盖篡改、越权及重复提交。通用 Agent `evaluate_answer` 只提供 AI 参考反馈，不写错题、掌握度或学习记录；正式记录使用可信练习提交。
- 多模态：图片先校验再识别成可编辑草稿，未知字段保留未知；确认 OCR 文字不等于确认可信答案。Web Speech 提供浏览器转写和朗读，文字始终可用，文本评价不含声学发音评分。
- 学习反馈：错因、记录、掌握度、画像反思及下一轮安排分开。一次数值变化不能证明考试成绩提高。

以下为 **P0 历史版本、合成账号**的运行截图，早于 P1/P2 页面拆分，不证明当前桌面/手机界面已验收：

![P0 历史引用画面](docs/evidence/p0-2026-11-09/chat-citation.png)

## 技术与目录

后端 Java 17、Spring Boot 3.3.1、MyBatis XML、MySQL、Redis、JWT。Web 前端采用 Vue Composition API、Vite、Pinia、Vue Router、Element Plus。当前主线只有 `frontend/demo1/`，旧小程序与 PPT 目录不在工作副本中。

```text
backend/src/main/java/demo16/backend/
  controller/       身份、请求与 REST/SSE 响应
  application/      应用服务
  service/          计划、画像、学习、错题与 RAG
  agent/            Function Calling、工具及运行上下文
  ai/               模型访问、上下文与显式评测用量采集
  mapper/           MyBatis 接口，配合 resources/mapper XML
frontend/demo1/     Vue Web 应用
tools/trial/        离线匿名试用记录工具
docs/               验收说明与脱敏合成样本证据
```

默认注册 9 个业务工具，本轮关闭计划写工具时导出 8 个；注册数和可用数不同。计划写工具须服务端开关与用户真实确认同时满足。身份由服务端解析，不接受模型覆盖。诊断工具与指标接口还需要诊断开关及管理员身份。

聊天、Agent、图片识题和诊断 OCR 默认统一使用 `deepseek-flash`，当前对应 DeepSeek-V4.1-Flash-1017；视觉请求默认复用 DeepSeek 密钥并关闭思考模式。历史 P2 记录使用的请求别名为 `deepseek-v4-flash`，保留原始记录。2026-11-10 至 11-11 的迁移验证覆盖五条图片入口、文字 REST 和 SSE，结果及范围见 [DeepSeek 视觉迁移](docs/deepseek-vision-2026-11-10.md)。模型名可由环境配置，材料须按实际响应和运行日期更新。

RAG 默认 `VECTOR_STORE=local`，支持真实 Embedding 与关键词检索。Embedding 不可用则明确降级关键词；热门推荐与回答引用分开。Milvus 为可选依赖，无需为了本地使用启动或删除已有集合。

## 环境与配置

- JDK 17、MySQL 8+、Redis 6+，Maven Wrapper。
- Node `^22.18.0 || >=24.12.0`，使用 npm 与现有锁文件；保留 Vue rc 及 overrides。
- 配置模板为 [后端模板](backend/.env.example) 和 [前端模板](frontend/demo1/.env.example)，已有配置不要覆盖。
- 后端不会自动读取 `.env`；通过 shell、IDE 或实际启动方式注入。JWT 密钥至少 32 字节，密码与模型密钥只放本机环境。
- Redis 的主机、端口、密码和库分别由 `REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`、`REDIS_DATABASE` 接入 [application.yml](backend/src/main/resources/application.yml)。
- 视觉配置为 `VISION_PROVIDER`、`VISION_API_URL`、`VISION_MODEL`、`VISION_TIMEOUT_SECONDS`、`VISION_THINKING_ENABLED`；`VISION_API_KEY` 未设置时复用 `ai.deepseek.api-key`，不要导出空值覆盖。旧 `GLM_API_URL`、`GLM_VISION_MODEL`、`ZHIPU_API_KEY` 不再控制默认视觉链路；手动切回智谱须同时设置供应商、地址、模型和对应密钥，详见后端模板。

YAML 默认 Embedding 维度 384；本机 P0 真实向量样本采用 Ollama `qllama/bge-small-zh-v1.5`、512 维。Ollama 的变量是 `EMBEDDING_API_URL=http://localhost:11434`、`EMBEDDING_PATH=/api/embed`，并配合实际 `EMBEDDING_MODEL`、`EMBEDDING_DIMENSION` 和非空 `EMBEDDING_API_KEY`。维度、索引和缓存需一起核对，不能直接截断向量或为排查删除数据。

完整业务需要已配置的数据库结构。P0/P1 增量 SQL 位于 `backend/sql/`，目前只在隔离库验证；主库没有自动升级。不要重新执行初始化或演示种子覆盖已有数据。

## 启动

Docker 完整启动入口位于仓库根目录。先启动 Docker Desktop（Linux 容器），然后执行 `powershell -NoProfile -ExecutionPolicy Bypass -File .\start-docker.ps1`；Linux/macOS 执行 `sh start-docker.sh`。脚本生成本机随机密钥并构建、启动应用 + MySQL + Redis，默认访问 `http://localhost:8088`。这是新空库，AI 密钥和内容数据需另行配置；现有本机数据库不会自动迁移。详见 [Docker 部署说明](docs/docker.md)。

下面为直接使用本机 Java/Node 的开发启动方式。

在仓库根目录开始，先启动 MySQL、Redis 并注入本机配置：

```powershell
Set-Location backend
.\mvnw.cmd spring-boot:run
```

另一个终端从仓库根目录开始：

```powershell
Set-Location frontend/demo1
npm ci
npm run dev
```

默认后端 8080，Vite 5173；Vite 代理 `/api` 和 `/audio`。核对 API 基址，避免重复拼接 `/api`。聊天 SSE 入口为 `POST /api/chat/send/stream`，停止入口为本人请求的 `POST /api/chat/requests/{requestId}/cancel`。

没有聊天模型密钥时不能完整演示 AI。旧 GLM 视觉样本的 429 记录保留；新 DeepSeek 视觉验收单独记录，不能据小样本宣称长期稳定或免费。P1 浏览器 GPU 子进程访问被拒，新版桌面/手机实际验收尚未完成。

## 验证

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

前端类型检查覆盖 utils/composables 与选定 Vue/JS 页面和关键接口，仍有 `checkJs=false`、`noImplicitAny=false`，不是全站严格检查。后端数据库集成与真实模型测试需显式环境开关；普通单元回归不调用外部收费模型。测试、真实模型、浏览器和学生试用的结果分别报告。

## P2 试用与成本

在仓库根目录执行 `python -m http.server 5180 --bind 127.0.0.1 --directory tools/trial`，打开 `http://localhost:5180` 使用 [匿名记录工具](tools/trial/index.html)。先取得用途同意，再记录五项任务、计时、困惑与继续使用意愿；可导出 JSON/CSV、排除重复参与者并汇总。原始记录不提交仓库，可暂存被忽略的 `backend/target/p2-trial-records/`，另在本机受控位置备份。

工具自动检查：`node --test tools/trial/trial-core.test.cjs tools/trial/trial-ui.test.cjs`；DOM 测试复用已安装的前端 jsdom。合成测试记录不会进入真实汇总。

本轮四场景各 1 个合成样本，共 7 次出站尝试；5 次聊天提供真实 usage，总 token 10222，Embedding 与视觉用量缺失。成本为公开单价计算区间，不是账户扣费；免费基础练习、AI 额度与进阶报告仅是待验证方案。源码及复算入口见 [P2 验收](docs/p2-acceptance.md)。

## 材料与来源

工作区同级 `传智杯/` 保存介绍、演示脚本、字幕和 P2 手册，位于仓库之外，不会随本仓库提交。旧 PDF/DOCX/视频/DEMO 未随本轮刷新。最新赛事规则、素材授权清单、完整团队信息和公网体验入口仍待核实。

[Gitee 项目页](https://gitee.com/iwillfevery1/StudyHelper) 在 2026-11-10 返回 HTTP 200；这不证明远端包含本次未提交改动或评审克隆权限。题库、词库、音频、字体及模型服务分别遵守其实际授权和条款，不声明全部原创或可公开再分发。
