from pathlib import Path
import zipfile, shutil, os, re
from pptx import Presentation

ROOT=Path(__file__).resolve().parent
OUT=ROOT/'提交材料'
OUT.mkdir(exist_ok=True)
source_zip=next(Path(r'E:/CodeLearning/伴学助手/1').glob('*.zip'))
source_ppt=next(Path(r'E:/CodeLearning/伴学助手/1').glob('*.pptx'))

# 1) Extract the executable demo payload and preserve the original runnable files.
with zipfile.ZipFile(source_zip) as z:
    sql_name=next(n for n in z.namelist() if n.endswith('studyhelper.sql'))
    config_name=next(n for n in z.namelist() if n.endswith('.md'))
    base_sql=z.read(sql_name)
    demo_config=z.read(config_name).decode('utf-8', errors='replace')
    original_entries={n:z.read(n) for n in z.namelist()}

# 2) Create a single database initializer: full demo schema/data + current Phase A tables + optional demo seed.
phase_sql=(ROOT/'backend/sql/schema-phase-a.sql').read_bytes()
demo_seed=(ROOT/'demo-seed.sql').read_bytes()
header='''-- StudyAgent 完整数据库初始化脚本\n-- 生成日期：2026-10-07\n-- 用法：mysql -uroot -p < 数据库初始化.sql\n-- 说明：包含 Demo 原始完整库、SM-2 复习表、错题本表和可选演示数据。\n\nCREATE DATABASE IF NOT EXISTS StudyHelper DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;\nUSE StudyHelper;\nSET NAMES utf8mb4;\nSET FOREIGN_KEY_CHECKS=0;\n\n'''.encode('utf-8')
footer='''\n\n-- 当前项目 Phase A 增量表\n'''.encode('utf-8')
optional='''\n\n-- 可选：演示数据（脚本会按 demo@example.com 查找用户；找不到时自动跳过）\n-- 如需导入，请取消下方脚本中的注释/按需执行 demo-seed.sql。\n'''.encode('utf-8')
full_sql=header+base_sql+footer+phase_sql+optional+demo_seed
(OUT/'数据库初始化.sql').write_bytes(full_sql)

# 3) Deployment guide.
deploy='''# StudyAgent 项目部署说明

生成日期：2026年10月7日
适用版本：StudyAgent 当前可执行 Demo

## 一、目录内容

- `StudyAgent-demo.jar`：可执行后端与内嵌前端
- `start.bat`：Windows 一键启动脚本
- `数据库初始化.sql`：完整数据库初始化脚本
- `项目部署说明.md`：本说明
- `PPT-更新版.pptx`：仅更新文字内容的答辩 PPT

## 二、运行环境

- Windows 10/11 或 Linux
- JDK 17 或更高版本
- MySQL 8.0 或更高版本
- Redis 7.x（推荐；未启动时部分缓存能力会降级）
- 可选：Docker Desktop，用于启动 Milvus
- 可选：DeepSeek、智谱 GLM、Embedding API Key

## 三、初始化数据库

1. 启动 MySQL，确认服务端口为 `3306`。
2. 在本目录打开 PowerShell 或 CMD。
3. 执行：

```bat
mysql -uroot -p < 数据库初始化.sql
```

脚本会自动创建 `StudyHelper` 数据库，并导入基础表、题库、学习资料、知识图谱、词汇数据、SM-2 复习表和错题本表。

如 MySQL 命令不在 PATH 中，可使用完整路径：

```bat
"C:\\Program Files\\MySQL\\MySQL Server 8.0\\bin\\mysql.exe" -uroot -p < 数据库初始化.sql
```

## 四、配置数据库与 AI

Demo 默认读取本机 MySQL：

- 数据库：`StudyHelper`
- 地址：`localhost:3306`
- 用户名：`root`
- 密码：以启动参数或配置文件实际设置为准

如果账号或密码不同，启动时覆盖：

```bat
java -jar StudyAgent-demo.jar ^
  --spring.datasource.username=你的用户名 ^
  --spring.datasource.password=你的密码 ^
  --server.port=8080
```

AI 能力通过启动参数传入，不要把真实 Key 写进压缩包：

```bat
java -jar StudyAgent-demo.jar ^
  --ai.deepseek.api-key=你的DeepSeekKey ^
  --ai.vision.api-key=你的智谱Key ^
  --embedding.api-key=你的EmbeddingKey
```

如果只演示基础页面、计划和本地数据，可先不配置 AI Key；对话、诊断、出题、批改和图片识别等能力需要对应服务密钥。

## 五、启动 Demo

### Windows

双击 `start.bat`，或执行：

```bat
java -jar StudyAgent-demo.jar
```

看到 Spring Boot 启动完成后，浏览器访问：

```text
http://localhost:8080
```

### 修改端口

```bat
java -jar StudyAgent-demo.jar --server.port=8090
```

然后访问 `http://localhost:8090`。

## 六、可选启动 Milvus

项目默认使用本地内存向量库，不启动 Milvus 也可以运行。需要 Milvus 时：

```bat
cd backend
docker compose up -d
```

确认 `19530` 和 `9091` 端口可用后，再启动应用。若 Milvus 或 Embedding 不可用，RAG 会自动回退到关键词检索。

## 七、推荐演示流程

1. 注册并登录。
2. 进入“学情诊断”，选择对话诊断或试卷诊断。
3. 查看六维能力画像。
4. 生成个性化学习计划。
5. 进入词汇、阅读、听力或语法任务。
6. 提交答案，查看 AI 评估、错因分析和掌握度变化。
7. 打开错题本和知识图谱，查看薄弱知识点。
8. 进入 AI 学伴，观察工具调用、资料引用和苏格拉底式辅导。

## 八、常见问题

### 1. 启动时报数据库连接失败
确认 MySQL 已启动、`StudyHelper` 已创建，并检查用户名、密码和端口。

### 2. AI 没有回复
检查 DeepSeek Key；如使用图片诊断，另外检查智谱 Key；如使用向量检索，检查 Embedding Key。

### 3. Redis 未启动
基础功能仍可运行，缓存和部分会话能力会降级；正式演示建议启动 Redis。

### 4. 端口被占用
使用 `--server.port=8090` 更换端口。

### 5. 浏览器刷新子页面出现 404
优先从 `http://localhost:8080/` 进入；内嵌前端已配置 SPA 路由回退。

## 九、安全注意事项

- 不要把真实 API Key 写入 JAR、PPT、SQL 或公开网盘。
- 演示结束后建议删除本机导出的用户数据和日志。
- 数据库初始化脚本仅用于比赛演示，请勿直接用于生产环境。
'''
(OUT/'项目部署说明.md').write_text(deploy,encoding='utf-8')

# 4) Update PPT text in place, preserving all shape geometry and styling.
prs=Presentation(str(source_ppt))
repls={
'2026.09':'2026.10',
'基于多智能体协同与知识图谱的自适应英语学习平台':'基于 AI Agent、知识图谱与 RAG 的自适应英语学习平台',
'一个具备 「规划·记忆·工具·反思」 四件套的英语学习智能体。':'一个具备「规划·记忆·工具·反思」能力的英语学习智能体。',
'从学情诊断到路径规划，从实时干预到记忆反思，\n形成一个持续自我优化的完整闭环。':'从学情诊断到路径规划，从实时干预到记忆反思，\n形成持续自我优化的学习闭环。',
'六大学习智能体':'五类核心训练工具 + 扩展学习接口',
'七类练习工具':'多类练习工具',
'六层递进式 RAG 语义检索':'混合 RAG 检索与多级回退',
'缓存 → 分词 → 关键词 → 评分 → 向量 → 兜底':'缓存 → 关键词 → 相关性排序 → 向量 → 兜底',
'Milvus 向量检索':'向量语义检索',
'384 维向量余弦相似度（可选启用）':'向量相似度检索（本地默认，Milvus 可选）',
'多模型统一网关 · 统一管理所有 AI 调用':'多模型统一网关 · 统一管理 AI 能力',
'DeepSeek + 智谱 GLM-4V + BGE Embedding + Milvus':'DeepSeek + GLM-4.6V + Embedding + LocalVectorStore / Milvus',
'Milvus 2.3.3':'Milvus 2.3.4（可选）',
'多智能体零侵入扩展':'Agent + 调度器协同扩展',
'策略模式 + 统一调度器，新增学习类型只需实现两个方法，系统可持续扩展':'稳定任务由调度器路由；对话能力由 Agent 按需调用工具，新增能力保持低侵入扩展',
'未来展望':'当前能力与后续扩展',
'间隔重复（遗忘曲线算法）':'SM-2 间隔重复复习',
'记忆注入层 · 画像 + 掌握度注入 Prompt':'记忆注入层 · 画像 + 掌握度 + 到期复习注入 Prompt',
}
# slide-specific small metric replacements
for si,slide in enumerate(prs.slides,1):
    for shape in slide.shapes:
        if not hasattr(shape,'text_frame') or not shape.has_text_frame: continue
        text=shape.text
        new=text
        for a,b in repls.items(): new=new.replace(a,b)
        if si==2 and text=='6': new='10'
        if si==2 and text=='学习智能体': new='Agent 工具'
        if si==2 and text=='RAG 检索层级': new='RAG 检索'
        if si==4 and text=='Spring Boot 3.3 · MyBatis · 7 Controllers · 18 Entities': new='Spring Boot 3.3.1 · REST/SSE 接口 · MyBatis'
        if si==4 and text=='MySQL 8.0 · Redis · Milvus 向量数据库': new='MySQL 8.0 · Redis · LocalVectorStore / Milvus'
        if si==4 and text=='6 个 LearningTool · FunctionDispatcher 统一调度': new='5 类训练工具 + 10 个 Agent 工具 · 统一调度'
        if si==6 and text=='AI 生成写作题目 + AI 批改作业文件': new='写作 / 翻译业务接口：题目生成、AI 批改与报告'
        if si==6 and text=='WritingTool': new='Writing / Translation'
        if si==6 and text=='6': new='5+'
        if si==11 and text=='Milvus 2.3.3': new='Milvus 2.3.4（可选）'
        if new!=text:
            # Keep the original shape/run formatting. Most source text boxes use one run.
            paragraphs=shape.text_frame.paragraphs
            if paragraphs and paragraphs[0].runs:
                paragraphs[0].runs[0].text=new
                for p in paragraphs:
                    for r in p.runs[1:]: r.text=''
            else:
                shape.text=new
ppt_out=OUT/'包你学会智能学伴-答辩PPT-更新版.pptx'
prs.save(str(ppt_out))

# 5) Build a convenient updated demo bundle containing the original executable payload plus current docs.
bundle=OUT/'可执行DEMO-更新版.zip'
with zipfile.ZipFile(bundle,'w',zipfile.ZIP_DEFLATED,compresslevel=6) as z:
    for name,data in original_entries.items(): z.writestr(name,data)
    z.writestr('可执行DEMO/项目部署说明-更新版.md',deploy.encode('utf-8'))
    z.writestr('可执行DEMO/数据库初始化-更新版.sql',full_sql)
    z.writestr('可执行DEMO/答辩PPT-更新版.pptx',ppt_out.read_bytes())
print('created',OUT)
