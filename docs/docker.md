# Docker 启动与镜像构建

仓库根目录的 `compose.yaml` 启动三个服务：`app`、`mysql`、`redis`。`Dockerfile` 在 Node 22 中按锁文件构建 Vue，再在 Java 17 / Maven 中把页面放入 Spring Boot 的 `static/` 并打包，最后使用 Java 17 JRE 运行。浏览器、REST、SSE 共用一个端口，刷新前端子路由由现有 `SpaForwardFilter` 处理。

`backend/docker-compose.yml` 仍仅用于可选的 Milvus；完整应用请在仓库根目录执行以下命令。

## 首次启动

需要已启动的 Docker Engine 和支持 `up --wait` 的 Compose 插件（v2.20+ 或 v5）。Windows 使用 Docker Desktop 的 Linux 容器模式。首次构建需联网拉取镜像和 npm/Maven 依赖；宿主机不需要安装 Node、Java、MySQL 或 Redis。

Windows PowerShell：

```powershell
Set-Location E:\CodeLearning\伴学助手\StudyAgent
.\start-docker.ps1
```

若本机策略禁止运行未签名脚本，可仅对此次进程执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\start-docker.ps1
```

Linux/macOS，在仓库根目录执行（生成随机密钥需要 `openssl`）：

```sh
sh start-docker.sh
```

脚本仅在根目录 `.env` 不存在时从 `.env.example` 生成配置，为 MySQL root、应用数据库账户、Redis 和 JWT 分别生成随机密钥。已有 `.env` 保留原值；仅复制模板时须手动替换 `__GENERATE_...__` 占位符。真实 `.env` 已被 Git 和镜像构建上下文排除。

一键脚本以根目录 `.env` 中声明的配置为准，临时隔离 shell 中同名的本机开发配置，Windows 脚本返回时恢复原进程环境。直接运行原生 `docker compose` 时仍遵循 Docker 的规则：shell 环境变量优先于 `.env`。如果电脑同时运行本机开发环境，启动、重建和应用配置更改时优先使用本项目脚本。

三个服务健康后，默认访问 **<http://localhost:8088>**，自行注册账号。8088 是宿主机端口，应用容器内使用 8080。修改根目录 `.env` 中的 `APP_PORT` 可调整宿主机端口。

只允许本机访问是默认配置。需要局域网访问时，设置 `APP_BIND_ADDRESS=0.0.0.0`，浏览器使用宿主机 IP 和实际端口；按实际访问来源更新 `CORS_ORIGINS`。远程浏览器语音能力还取决于 HTTPS 和浏览器支持。

## AI 配置与初始数据

首次启动允许模型密钥为空，便于先核对网页、注册登录和数据库。AI 功能需要在**仓库根目录 `.env`** 填写 `DEEPSEEK_API_KEY`，然后运行：

```powershell
.\start-docker.ps1 -NoBuild
```

Linux/macOS 使用 `sh start-docker.sh --no-build`。Compose 会按新环境配置重建应用容器，无需重建镜像。`VISION_API_KEY` 为空时复用 DeepSeek 密钥；更换视觉供应商时同时设置 provider、url、model 和 key。容器配置通过 Compose 显式注入，不依赖 Java 自动读取 `.env`，也不读取 `backend/.env` 或前端本机 `.env`。

默认 `VECTOR_STORE=local`，不启动 Milvus。未配置有效 Embedding 时如实降级到关键词检索；新库没有检索资料时不会产生真实引用。使用宿主机 Ollama 可在 `.env` 中设置：

```dotenv
EMBEDDING_API_URL=http://host.docker.internal:11434
EMBEDDING_API_KEY=ollama
EMBEDDING_MODEL=qllama/bge-small-zh-v1.5
EMBEDDING_PATH=/api/embed
EMBEDDING_DIMENSION=512
```

维度必须与实际模型输出一致，Ollama 也须允许容器访问。容器中的 `localhost` 指容器自身。可选 Milvus 的地址同理，保持索引维度与 Embedding 一致。

新 MySQL 数据卷只执行 `deploy/mysql/001-schema.sql`，建立当前 Mapper 所需的空表，包括角色、错题重练、学习记忆和请求幂等结构。**没有默认账号，也不自动导入词库、题库、知识图谱、学习资料或听力音频。** 相关练习和检索需要经审核的内容数据；本机已有账号和学习记录不会自动迁移进容器。镜像构建排除了本机音频目录。

该 SQL 只适用于空库，不是旧库升级脚本。MySQL 官方入口只在数据目录首次初始化时执行它。已有卷不会因重新构建镜像再次建表或应用新迁移；后续结构升级应先备份，再核对 `backend/sql/` 中相应增量脚本和前置条件。

## 常用命令

均在仓库根目录执行：

```powershell
# 已有镜像和 .env 时一键开启
.\start-docker.ps1 -NoBuild

# 修改源码后重新构建并启动
.\start-docker.ps1

# 查看服务状态和最近日志
docker compose ps
docker compose logs --tail=100 app mysql redis

# 停止容器并保留数据卷
docker compose down
```

Linux/macOS 对应使用 `sh start-docker.sh --no-build` 跳过构建，或 `sh start-docker.sh` 重新构建。没有同名 shell 配置时，也可直接运行 `docker compose up -d --build --wait --wait-timeout 240`。

MySQL 和 Redis 使用独立命名卷，默认不映射宿主机端口。头像保存在应用的 `/app/uploads/avatars`，由 `app-uploads` 命名卷持久化。`docker compose down` 后数据仍保留；不要用 `down -v` 作为常规重启命令，它会删除数据库、缓存和头像卷。MySQL 首次初始化后的密码存储在数据库内，单改 `.env` 不会修改现有数据库账户密码，应保留该文件或按数据库密码轮换流程操作。

应用健康检查请求打包后的 `index.html`；数据库健康检查使用应用账户经 TCP 查询幂等表，Redis 使用认证 PING。健康状态证明基础进程与依赖可用，不代表真实模型、题库内容或完整学习流程已经验收。

## 镜像交付

```sh
# 只构建应用镜像；不把 .env、数据库卷或宿主机 node_modules 打进镜像
docker build -t studyagent:local .

# 导出应用镜像，供另一台同架构机器加载
docker save -o studyagent-image.tar studyagent:local
docker load -i studyagent-image.tar
```

目标机器还需要 `compose.yaml`、`deploy/mysql/001-schema.sql`、`.env.example` 和对应启动脚本；运行启动脚本的“不构建”选项生成本机密钥并启动。MySQL/Redis 镜像默认在线拉取。离线交付需另外保存和加载 `mysql:8.0`、`redis:7.4-alpine`，应用镜像本身不包含它们。镜像导出文件和本机 `.env` 不提交到 Git。

## 排查

- 提示 Docker 引擎未运行：启动 Docker Desktop，确认使用 Linux 容器。
- 镜像或依赖下载失败：检查 Docker Desktop 的网络/代理及 npm、Maven 仓库可达性，再重跑启动脚本；不需要删除数据卷。
- 8088 被占用：改 `.env` 的 `APP_PORT` 后重启 Compose。
- MySQL 不健康：检查 `docker compose logs --tail=100 mysql`。首次初始化失败时先核对报错；有数据的卷不能直接删掉重试。
- 应用不健康：检查 app 日志、JWT 长度和数据库配置。当前容器使用内部服务名 `mysql` / `redis`，宿主机现有数据库不参与默认启动。
- AI 无响应：核对根目录 `.env` 中实际模型密钥、服务地址和模型名，配置变更后执行 `docker compose up -d --wait`。

镜像构建执行前后端生产打包并跳过后端测试；开发回归仍应按仓库 README 单独执行。实际容器验证结果另附在本文件末尾，未执行的项目不视为通过。

启动后可用 Python 3.10+ 执行 HTTP 冒烟检查：

```sh
python deploy/smoke_test.py
# 使用其他端口时：
python deploy/smoke_test.py --base-url http://127.0.0.1:8089
```

该检查创建一个临时合成账号，验证静态资源、SPA 深层路由、REST/SSE 鉴权、注册登录和主要数据库读取接口，最后删除此次账号。不调用模型；若登录本身失败，会报告需要人工清理的临时账号名。

## 本次验证记录

2026-11-11，基于代码 `674137e` 加本次未提交的 Docker 配置，在 Windows Docker Desktop / Linux 容器环境执行：

- Compose 配置、PowerShell 语法和 Linux shell 语法检查通过；JWT 长度、账户配置及数据库端口未暴露已核对。
- 全新临时 MySQL 8.0 容器成功执行此基线，创建 22 张表；22 个持久化实体的全部字段均有对应列。
- 在隔离数据库和带密码的临时 Redis 中运行已有 `P0DatabaseIntegrationTest`（4 项）、`P1DatabaseIntegrationTest`（7 项）、`RedisCacheIntegrationTest`（1 项）：共 12 项通过，0 失败、0 跳过。临时测试容器已移除，应用数据卷未参与测试。
- 镜像 `studyagent:local` 构建成功，ID 前缀 `eee99d683f2b`，本机报告大小约 597 MB，以用户 `10001:10001` 运行。Vue 在 Node 22.23.2 容器中按锁文件构建；后端在 Java 17 容器中重新编译 223 个源文件并完成打包。首次网络拉取较慢，本次构建复用了本机已下载的 Maven 依赖缓存，未将 Maven 设置或凭据加入镜像。
- `app`、`mysql`、`redis` 全部通过健康检查，应用绑定 `127.0.0.1:8088`。MySQL 创建 22 张空表；Redis 带密码 PING 返回 PONG，无密码请求返回 NOAUTH。
- `python deploy/smoke_test.py`：23 项检查通过，覆盖 3 个 SPA 路径、7 个 JS/CSS 资源、REST/SSE 未登录拒绝、注册登录及主要数据读取接口；临时合成账号已删除。
- 实际执行 `docker compose down`，再用 Windows PowerShell 5.1 执行 `start-docker.ps1 -NoBuild`：三个容器重新创建并健康运行，原合成账号可登录、重启前 JWT 仍有效、`.env` 文件摘要保持一致；此持久化测试账号已删除。
- 修正并核对一键脚本对同名开发环境变量的隔离及调用者环境恢复。本次已启用数据卷的密码和已提供的聊天密钥只保留在本机被忽略的 `.env` 中；新安装仍生成随机数据库、Redis 和 JWT 密钥。

未执行聊天/视觉模型功能联调，也未导入内容数据或进行浏览器交互验收。启动时 Embedding 探活因未配置有效密钥返回 401，RAG 已降级为关键词检索；这不代表 AI 效果、已有数据迁移或完整学习流程验收通过。Linux 启动脚本通过 shell 语法检查，未在独立 Linux/macOS 宿主机上执行完整启动。原始构建及数据库回归日志保存在本机被 Git 忽略的 `backend/target/docker-final-build.log`、`docker-db-tests.log` 和 `docker-restart.log`。
