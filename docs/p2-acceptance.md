# P2 实现与验收记录

核对日期：2026-11-10，Asia/Shanghai。基线 `af0f097d093e7c24126e8cb5d5d01a8c26e3a1ef`，承接既有 P0/P1 工作副本，未提交/推送。保留用户已有删除、备份、预览目录和其他无关修改。源码内容由 [source-snapshot.json](evidence/p2-2026-11-10/source-snapshot.json) 固定，实际检查由 [validation.json](evidence/p2-2026-11-10/validation.json) 记录。

**本轮已完成 P2 工具、成本采集与材料同步。真实学生尚未组织，不能标成 P2 所有真实验收已经通过。** 用户明确选择先完成试用工具和材料；当前真实参与者为 0，未制造访谈、使用意愿、提分或支付结果。

## 1. 三项交付

| 项目 | 本轮完成 | 仍需外部/真实验收 |
| --- | --- | --- |
| P2-01 学生试用 | 离线匿名记录、用途说明、五项固定任务、计时/暂停/刷新恢复、四类结果、继续使用意愿（可不回答）、JSON/CSV 导出、多文件汇总与重复参与者拒绝；主持人手册与统计口径 | 团队招募 5–10 名真实学生、记录观察和失败、复查匿名化；当前 0 人 |
| P2-02 成本边界 | 三类 WebClient 的显式评测采集器；四场景各 1 真实合成样本、7 次出站尝试、实报 token 与失败；公开价格来源快照、精确 Decimal 复算和服务方案假设 | 视觉 429 的成功用量、可用 Embedding 的完整成本、更多样本与账户账单；没有付费证据 |
| P2-03 材料一致 | 仓库 README、参赛介绍、视频脚本、38 条 SRT、8 张结构图、生成脚本、表述—实现—证据矩阵；同步模型别名、9 注册/8 导出工具、语音和写入边界 | 最新赛事规则、原创/前序参赛证明、团队与素材授权、评审克隆/公网入口、新版浏览器画面和最终 DOCX/PDF/视频 |

## 2. 匿名试用工具

入口：[tools/trial/index.html](../tools/trial/index.html)。在仓库根目录执行：

```powershell
python -m http.server 5180 --bind 127.0.0.1 --directory tools/trial
```

打开 `http://localhost:5180`。工具独立于学伴登录，默认不上传记录。只采集随机编号、备考/设备/浏览器类别、版本、任务结果与脱敏观察。先取得用途同意，再记录；导出文件由主持人自行保管、核对和按约定删除。完整说明见工作区 `传智杯/P2-学生试用手册.md`。

每次仅一项任务计时，休息可暂停，刷新恢复暂停快照；关闭页面期间不计时。未开始不能直接标成功；明确记录独立完成、协助完成、失败、未执行。草稿排除出完整会话完成率并单列，失败和未执行保留在分母。无样本比例/中位数为 null。汇总拒绝重复参与者或会话，多版本明确提示需分别汇总。CSV 保护公式前缀，文字使用 textContent/value 渲染。

工具不能自动核实参与者身份、判断教学正确性或识别备注中的人名；主持人须核对。它不代表全站埋点或全站计时。继续使用意愿与付费无关，`paymentInterview=not_asked`、`paymentEvidence=none`。

真实采集状态见 [trial-status.json](evidence/p2-2026-11-10/trial-status.json)。单元/DOM 测试中的合成数据未写入真实记录。

## 3. 真实成本采集

[AiUsageAudit](../backend/src/main/java/demo16/backend/ai/usage/AiUsageAudit.java) 在 [WebClientConfig](../backend/src/main/java/demo16/backend/config/WebClientConfig.java) 接入三类客户端；仅显式 scope 激活。普通请求不做全量用量日志，未新增数据库表、公开诊断接口、账单或前端隐式写确认。采集器不保留提示词、图片、正文、密钥、完整 URL 或异常消息。

scope 按同步评测线程隔离，记录每次出站尝试的状态、请求/响应模型名、耗时与供应商 usage。HTTP 错误、传输失败和取消都有记录，SSE 透传标未计量。缺失不填零，不推算 token，也不扩散到后台线程；这不是应用级计费系统。

[P2CostAcceptanceTest](../backend/src/test/java/demo16/backend/P2CostAcceptanceTest.java) 只允许 `studyhelper_p0_*`，使用已有合成账号。实际诊断与反思的数据库写入由测试事务回滚，结束后尝试失效该合成画像缓存；本轮 Redis 客户端连接不可用，读取回退 MySQL，未验证缓存命中。[只读复核](evidence/p2-2026-11-10/rollback-check.json) 确认六维画像恢复到测试前。评测 spy 始终执行真实模型方法，仅记录合成请求/输出，不模拟供应商结果。

| 场景 | 出站次数 | 实报聊天输入 / 输出 token | 实际结果 |
| --- | ---: | ---: | --- |
| 文字自述诊断 | 1 | 613 / 216 | 真实诊断响应；不是完整多轮诊断所有轮次 |
| 检索答疑 | 3 | 5674 / 424 | 两次聊天，一次 Embedding 连接失败；关键词命中 4 条、明确降级 |
| 视觉识题 | 1 | 缺失 | HTTP 429，未提供可用草稿或 usage |
| 反思审核 | 2 | 3139 / 156 | 候选与独立批评两次请求，本样本审核通过，未保存下一轮计划 |

5 次聊天报告总 token 10222。请求 `deepseek-v4-flash`，实际响应 `deepseek-flash`，thinking=false。视觉请求 `glm-4.6v-flash`；Embedding 配置为本机 Ollama 512 维，11434 未监听。首次本地字段映射错误在发送前终止，修正后四场景只采集一轮，视觉失败未重跑。

原始合成输入/输出、模型请求/输出、轨迹、耗时、usage 与失败：[cost-raw.json](evidence/p2-2026-11-10/cost-raw.json)。费用为实报用量乘公开单价的 USD 区间，不能称账单扣费。诊断与反思可完整计算本次 API 部分；RAG 只得到聊天小计，视觉未知。托管、电费、优惠、税费、汇率等未测量。

来源与复算：[public-sources.json](evidence/p2-2026-11-10/public-sources.json)、[pricing-rates.json](evidence/p2-2026-11-10/pricing-rates.json)、[cost-summary.json](evidence/p2-2026-11-10/cost-summary.json)、[成本脚本](../backend/scripts/p2_cost_report.py)。公开网页摘录说明旧 DeepSeek 别名映射以及 GLM Flash 免费标价；免费标价不能替代本次缺失用量或可用性。

再次真实采集必须使用新 `P2_COST_RUN`，已有原始文件不会覆盖。价格采集也要求新的输出目录。普通回归不调用外部模型；具体运行命令在工作区 `传智杯/P2-成本与服务边界.md`。

## 4. 实际执行的检查

本机 Windows、JDK 17.0.19、Maven 3.9.16、Node 22.23.2，MySQL 使用既有隔离库。Maven 实际使用本机命令和 `-Dmaven.repo.local=C:/Users/Justin/.m2/repository`。

| 检查 | 结果与范围 |
| --- | --- |
| 后端完整回归 | 169 项中 165 执行通过、4 跳过，零失败/错误；显式启用 P0/P1 MySQL 集成。跳过 P0 live、P1 performance、P1 vision、P2 cost；不混入历史已删除测试的旧 XML |
| 新用量采集回归 | 6 项通过，包含真实 usage 保留、缺失/非法字段、HTTP 429 重试计数、Ollama 输入计数、线程/嵌套隔离、SSE 透传与取消 |
| P2 真实成本采集 | 独立显式运行通过，四场景均到达出站客户端；“记录通过”包含视觉失败，不等于视觉业务通过 |
| 后端打包 | 成功。首次 jar 被已运行的开发服务锁定，停止该隔离服务后打包并重新启动；未停止 MySQL/Redis 或清空数据 |
| 试用工具检查 | 8 项 Node/jsdom 测试通过，覆盖用途同意、计时、刷新、结果与退出、重复导入/无样本、CSV 保护、五项任务及导出结束流程；不宣称真实浏览器或学生完成 |
| 成本复算检查 | 4 项 Python 测试通过，覆盖缓存分项、缺失 token、失败任务总额未知及不一致数据 |
| 材料 | 本地链接、38 条 SRT 时序/时长和脚本文字一致性、8 图生成、已知本机敏感值扫描和 diff 检查，结果见 validation.json |

本轮未修改主 Web 应用源码，不重复把 P1 的 38 项前端测试、lint、类型与构建称为 P2 新运行。P1 桌面/手机实际验收受 Chrome GPU 权限限制；本轮新增记录工具只有 DOM 自动检查与本机 HTTP 资源可访问检查，没有新造浏览器截图。

材料源位于仓库父目录 `传智杯/`，已同步但不会自动进入 `StudyAgent` 的 Git 提交。旧 PDF/DOCX/成片和历史 DEMO 未重新生成。没有执行 commit、push、发布或发送外部消息。

## 5. 已知边界

1. 真实学生、继续使用意愿和支付记录均待采集；本轮用户已明确先完成工具材料。
2. 视觉 429、Embedding 不可用、当前浏览器桌面/手机验收未完成，成功画面不可补造。
3. P2 核对时发现的通用 [EvaluateAnswerTool](../backend/src/main/java/demo16/backend/agent/tools/EvaluateAnswerTool.java) 写入缺口，已在后续完整测试中修复：只给参考反馈，移除错题/掌握度写入和出题触发画像反思；正式提交仍使用服务端可信题目。详见 [本轮完整测试](full-test-2026-11-10.md)。原始 P2 证据保留，不回填为新版结果。
4. 最新赛事规则、完整授权、原创/前序参赛声明、远端克隆权限和公网体验地址仍待有效来源核对。候选旧官网 404 不能证明赛事不存在，Gitee 页面 200 也不证明当前改动已交付。
5. 小样本成本不是全量成本分布，公开单价计算不是实际账单；诊断、画像或掌握度变化不是学习成绩提升证据。
