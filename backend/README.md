# 后端启动与配置

本目录为伴学助手 Spring Boot 后端，当前配置以 pom.xml 和 src/main/resources/application.yml 为准。

- [项目介绍、架构与团队](../README.md)
- [完整环境配置、依赖、数据库迁移及运行指南](../环境配置.md)
- [后端环境变量模板](.env.example)

在已配置数据库、Redis 并显式注入环境变量的终端执行：

```powershell
.\mvnw.cmd spring-boot:run
```

后端不自动加载 `.env`。完整基础建库 SQL 当前缺失，`sql/` 只提供增量迁移；请先阅读环境配置文档。
