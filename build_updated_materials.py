from pathlib import Path
from docx import Document
from docx.shared import Inches, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from reportlab.lib import colors
from reportlab.lib.pagesizes import landscape, A4
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, PageBreak

ROOT=Path(__file__).resolve().parent; OUT=ROOT/'outputs'; OUT.mkdir(exist_ok=True)
DOCX=OUT/'包你满意队-技术报告-更新版.docx'; PDF=OUT/'包你满意队-技术报告-更新版.pdf'; INTRO=OUT/'包你学会智能学伴-项目介绍-更新版.pdf'

def shade(cell, fill):
    p=cell._tc.get_or_add_tcPr(); s=OxmlElement('w:shd'); s.set(qn('w:fill'),fill); p.append(s)
def cell_text(cell,text,bold=False,color='000000'):
    cell.text=''; p=cell.paragraphs[0]; p.paragraph_format.space_after=Pt(0); r=p.add_run(str(text)); r.bold=bold; r.font.name='Microsoft YaHei'; r._element.rPr.rFonts.set(qn('w:eastAsia'),'Microsoft YaHei'); r.font.size=Pt(9); r.font.color.rgb=RGBColor.from_string(color)
def table(doc,heads,rows):
    t=doc.add_table(rows=1,cols=len(heads)); t.alignment=WD_TABLE_ALIGNMENT.CENTER; t.style='Table Grid'
    for i,h in enumerate(heads): cell_text(t.rows[0].cells[i],h,True,'FFFFFF'); shade(t.rows[0].cells[i],'1F4E79')
    for row in rows:
        cs=t.add_row().cells
        for i,v in enumerate(row): cell_text(cs[i],v)
    doc.add_paragraph(); return t
def heading(doc,text,level=1): doc.add_heading(text,level=level)
def body(doc,text):
    p=doc.add_paragraph(); p.paragraph_format.first_line_indent=Pt(18); p.paragraph_format.line_spacing=1.35; p.paragraph_format.space_after=Pt(5); p.add_run(text)

def build_docx():
    d=Document(); s=d.sections[0]; s.top_margin=Inches(.65); s.bottom_margin=Inches(.65); s.left_margin=Inches(.75); s.right_margin=Inches(.75)
    st=d.styles; st['Normal'].font.name='Microsoft YaHei'; st['Normal']._element.rPr.rFonts.set(qn('w:eastAsia'),'Microsoft YaHei'); st['Normal'].font.size=Pt(10.5)
    for n,z,c in [('Heading 1',15,'1F4E79'),('Heading 2',12,'2F75B5')]:
        st[n].font.name='Microsoft YaHei'; st[n]._element.rPr.rFonts.set(qn('w:eastAsia'),'Microsoft YaHei'); st[n].font.size=Pt(z); st[n].font.color.rgb=RGBColor.from_string(c)
    p=d.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER; p.paragraph_format.space_before=Pt(45); p.add_run('2026年第八届全球校园人工智能算法精英大赛\n').bold=True; r=p.add_run('算法创新赛 技术报告\n\n'); r.bold=True; r.font.size=Pt(25); r.font.color.rgb=RGBColor(31,78,121); r=p.add_run('包你学会智能学伴（StudyAgent）'); r.bold=True; r.font.size=Pt(18)
    p=d.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER; p.add_run('参赛团队：包你满意队\n项目负责人：区伟轩\n更新日期：2026年10月7日').font.size=Pt(11); d.add_page_break()
    heading(d,'作品简介'); body(d,'包你学会智能学伴是一款面向英语学习者的 AI 原生自适应学习平台。项目围绕“诊断—规划—执行—评估—反思”构建闭环：系统通过对话、试卷、文件/图片和直接评估四类方式形成词汇、语法、阅读、听力、写作、口语六维画像；再结合知识图谱、学习目标和截止日期生成计划。学习过程中，传统任务调度器负责词汇、阅读、听力、口语、语法等训练，AI Agent 则通过 ReAct 循环自主调用画像、掌握度、资料检索、出题、批改和计划工具，回答时结合真实学情并遵循苏格拉底式引导。平台采用混合 RAG、引用溯源、错题回写、SM-2 复习、难度加权掌握度和计划完成自动反思，让系统从一次性答题工具升级为可持续优化的智能学伴。')
    heading(d,'一 项目概述'); heading(d,'（一）背景与意义',2); body(d,'现有英语学习工具往往把背词、听力、阅读和作文拆散，用户数据互不连通；计划通常千篇一律，无法反映个人薄弱点；做题后只得到对错，缺少错因解释、针对性复习和长期跟踪。StudyAgent 将学情画像、学习计划、题目练习、知识图谱、错题本和 AI 对话统一到同一学习空间，使学生能够看到知识点掌握变化，也使 AI 能够在后续对话中基于证据提供帮助。')
    heading(d,'（二）产品定位与功能范围',2); table(d,['模块','当前实现'],[('学情诊断','对话状态机诊断、试卷组卷、文件/图片识别、直接评估；输出六维画像'),('AI 学伴','多轮对话、ReAct 工具调用、苏格拉底式辅导、学情记忆注入、RAG 引用'),('学习计划','画像驱动生成计划、计划详情、任务状态、AI 调整与完成后反思'),('学习中心','词汇、听力、口语、阅读、语法、写作、翻译、学习报告'),('记忆闭环','错题入库与去重、知识点掌握度、SM-2 到期复习、跨会话历史'),('可视化与激励','知识图谱、掌握度颜色、积分、连续学习、学习小组、个人中心')])
    heading(d,'（三）技术亮点',2); table(d,['亮点','与当前代码一致的实现'],[('Agent 自主编排','AgentOrchestrator 以最多5轮 ReAct 循环驱动模型决策；ToolRegistry 自动发现工具并导出 Function Calling Schema'),('四道安全护栏','工具白名单、参数 JSON 校验、服务端身份覆盖、轮次上限与重复调用去重；写操作默认不暴露且需确认'),('混合 RAG','Redis 缓存、中文二元分词、英文分词、多关键词 MySQL 召回、相关性排序、向量检索及热门资料兜底'),('自适应反思','计划全部完成或对话练习达到阈值后重估画像；只覆盖 AI 明确返回的维度，失败不阻断主流程'),('安全与可解释','输入敏感内容与提示词注入检测、输出净化；工具轨迹、阶段事件和资料引用可返回前端'),('稳定性','JSON 容错解析、LLM 重试与降级、SSE 心跳、用户停止时取消上游并保存部分回答')])
    heading(d,'二 系统架构与 Agent 运行机制'); heading(d,'（一）分层架构',2); table(d,['层次','主要组件','职责'],[('前端层','Vue 3、Vite、Pinia、Element Plus；另有 uni-app 端','页面交互、训练流程、图谱与对话流式展示'),('接口层','Spring Boot Controller、JWT 拦截器','认证、参数接收、REST/SSE 接口和当前用户身份'),('应用服务层','诊断、计划、学习、聊天、错题、掌握度、知识图谱服务','编排业务流程并保持数据一致性'),('Agent 层','AgentOrchestrator、ToolRegistry、10 个工具适配器','自主选工具、执行、回传观察结果和生成最终答复'),('模型与数据层','DeepSeek、GLM-4.6V、Embedding、MySQL、Redis、本地向量库/Milvus','模型推理、视觉识别、向量化、持久化和缓存')])
    heading(d,'（二）Agent 工具与调用流程',2); body(d,'当前 Agent 工具包括：get_student_profile、get_knowledge_mastery、get_today_tasks、get_wrong_questions、search_materials、generate_questions、evaluate_answer、tutor_guide、generate_learning_plan 和 system_time（诊断工具）。其中生成计划属于写操作，默认不向模型暴露；模型不能自行伪造 studentId，身份始终取自服务端 AgentContext。一次请求先做输入安全检测，再由模型判断是否需要工具；工具结果加入消息上下文后继续决策，最多运行五轮，最终返回文本、工具轨迹、引用和阶段事件。')
    heading(d,'（三）训练工具架构',2); body(d,'FunctionDispatcher 仍承担计划任务的稳定路由，按任务类型注册 VocabularyTool、ReadingTool、ListeningTool、SpeakingTool 和 GrammarTool。每个工具提供 prepare 与 evaluate 两个阶段，负责生成训练内容和提交 AI 评估；写作、翻译等功能通过对应的业务接口提供。该结构把“稳定的任务执行”与“灵活的对话 Agent”分开，避免多轮模型调用破坏有状态训练流程。')
    heading(d,'（四）流式对话',2); body(d,'聊天接口通过 SSE 发送 phase、token、done 等事件，并使用心跳维持长连接。前端点击停止或连接断开时，后端将取消标记传递到上游生成，停止继续发送，并将已收到的部分回答保存到会话历史，避免因中断造成内容丢失。')
    heading(d,'三 学情诊断与自适应路径'); heading(d,'（一）四类诊断入口',2); body(d,'对话诊断采用七阶段状态机逐步收集目标、基础、时间、学习习惯和能力信息；试卷诊断按难度比例自动组卷；文件/图片诊断使用 GLM-4.6V 识别试卷、笔记或错题，再由大模型完成结构化分析；直接评估允许用户上传材料并补充文字说明。四类入口最终统一写入六维学情档案。')
    heading(d,'（二）计划与反思闭环',2); body(d,'系统以目标考试、目标分数、截止日期和六维画像生成周计划与日任务。任务提交后记录分数、时长和薄弱知识点；计划的全部任务完成后触发 PlanReflectionService，汇总学习记录、原画像和知识点掌握度，由 AI 重估学情，再生成下一轮计划。对话中的出题/批改交互也可在达到配置阈值后触发重估。反思采用字段级安全覆盖，避免 AI 未返回的维度被清空，并用计划 ID 去重。')
    heading(d,'（三）知识图谱路径',2); body(d,'知识图谱由知识点、题目关联和前驱/后继/关联关系组成。KnowledgeGraphService 依据薄弱点找到目标节点，沿前驱关系扩展，再按难度从易到难排序；节点掌握度低于 60% 时在前端图谱中放大显示。任意两个知识点之间的可达路径使用 BFS 回溯，确保推荐路径短且可解释。')
    heading(d,'四 RAG 与学习记忆'); heading(d,'（一）混合检索链路',2); table(d,['阶段','实现'],[('缓存','按查询内容和 Top-K 生成 Redis Key，缓存 60 分钟；缓存异常不影响检索'),('关键词','中文 Bigram 与英文单词分词，过滤中英文停用词；多关键词查询 learning_material 并去重'),('排序','标题、主题、标签、正文分别赋权，并叠加使用次数和浏览次数'),('向量','默认本地内存向量库，启动后异步构建；也支持切换 Milvus，Embedding 不可用时回退关键词'),('兜底','关键词与向量均无结果时返回热门学习材料，保证对话仍有上下文'),('引用','返回带 index 的 citation，回答按 [n] 标注，前端渲染为可追溯来源卡片')])
    heading(d,'（二）掌握度与复习',2); body(d,'知识点掌握度不再采用简单累计正确率，而是采用难度加权 EMA：new = old + (result - old) × α × w，其中 α=0.4，难度 1—5 对应权重 0.7—1.1，结果限制在 0—100。单次题目越难，对掌握度调整越敏感。单词复习采用 SM-2：认识、模糊、不认识分别映射为 5、3、1 分；遗忘后间隔重置为 1 天，记住后按 1、6、interval×ease 推进，间隔上限 365 天。')
    heading(d,'（三）错题闭环',2); body(d,'AI 批改成功后可将错题写入错题本，按题干去重并累加错误次数，同时匹配知识图谱节点。错题可标记解决并安排重练；PromptContextService 会将到期单词复习、错题重练、薄弱知识点和画像摘要注入 Agent 上下文，使“今天学什么”从泛化建议变成有依据的主动提醒。')
    heading(d,'五 多模型、安全与工程保障'); table(d,['能力','模型或组件','用途'],[('文本模型','DeepSeek API（deepseek-v4-flash）','对话、诊断、计划、出题、批改、知识图谱关系推断'),('视觉模型','智谱 GLM-4.6V','图片 OCR、试卷/笔记识别与结构化输入'),('Embedding','BAAI/bge-small-zh-v1.5','384 维文本向量；通过兼容接口调用'),('持久化','MySQL 8、MyBatis、Redis','业务数据、会话缓存、RAG 缓存和复习队列'),('向量存储','LocalVectorStore / Milvus','本地内存检索适合演示，Milvus 适合规模化部署'),('认证','JWT HS256、CurrentUser','服务端解析当前用户，防止客户端通过 studentId 越权')]); body(d,'安全服务采用输入检测、提示词注入检测和输出净化三层规则。输入侧拦截学术不端、违法危险内容和越权请求；Agent 侧限制工具白名单、参数结构、调用轮次和身份；输出侧清理堆栈、内部类名、连接串和密钥样式信息。写操作默认关闭，用户确认后才允许执行。')
    heading(d,'六 项目创新与应用价值'); table(d,['创新点','价值'],[('从 FunctionDispatcher 到 ReAct Agent','稳定任务由调度器执行，开放问答由 Agent 按需取证，兼顾可控性与灵活性'),('引用可追溯的混合 RAG','同时保留语义召回和字面精确，检索模式、工具轨迹和来源均可解释'),('计划完成自动反思','学习记录会反向更新画像和计划，系统不止生成一次性方案'),('掌握度与间隔复习联动','难度加权 EMA 衡量知识变化，SM-2 管理复习节奏，形成记忆闭环'),('教育安全边界','苏格拉底式引导、学术不端拦截和写操作确认，降低 AI 变成抄答案工具的风险')]); body(d,'项目适合四六级、雅思托福、中高考英语和日常提升等场景。C 端可提供免费基础训练与会员增值服务；B 端可面向学校和机构提供学情看板、内容管理、智能组卷与 API 能力。')
    heading(d,'七 技术栈与项目状态'); table(d,['层级','当前采用'],[('后端','Java 17、Spring Boot 3.3.1、MyBatis、Spring WebFlux/Web、JWT、Swagger'),('前端','Vue 3、Vite、Pinia、Vue Router、Element Plus、Sass；另有 uni-app 端'),('数据与部署','MySQL 8、Redis、Docker Compose；Milvus 可选，默认 local 向量库'),('解析与语音','Apache POI、PDFBox、浏览器 Web Speech API，支持文档上传、语音输入和朗读'),('验证','后端包含 Agent、RAG、JSON 容错、安全、掌握度、SM-2 和错题服务测试；前端包含 Markdown 与图表几何测试')])
    heading(d,'八 团队与原创性声明'); body(d,'团队名称：包你满意队。项目负责人及核心开发：区伟轩，负责系统架构、前后端实现、Agent 调度、知识图谱、RAG、学情反思和部署集成。项目核心方案、业务代码、数据库设计和交互界面由团队独立完成；所使用的开源框架和模型服务均按其许可与服务条款使用，题库与学习资料来自公开或合法渠道。')
    heading(d,'附录 技术事实修订说明'); body(d,'相较旧版材料，本版根据 2026 年 10 月 7 日项目代码核对并修订：将原“六大学习智能体”改为“FunctionDispatcher 的五类稳定训练工具 + Agent 工具注册表”；将原六层 RAG 表述更新为 Redis、关键词、相关性排序、向量与热门资料兜底的混合链路；补充了 Agent 最多五轮、写操作确认、服务端身份覆盖、SSE 取消与部分回答保存、难度加权掌握度、SM-2、错题闭环和安全服务等已落地机制。')
    for sec in d.sections: sec.footer.paragraphs[0].alignment=WD_ALIGN_PARAGRAPH.CENTER; sec.footer.paragraphs[0].add_run('包你学会智能学伴（StudyAgent） · 技术报告更新版').font.size=Pt(8)
    d.save(DOCX)

def cnfont():
    for p in [Path('C:/Windows/Fonts/msyh.ttf'),Path('C:/Windows/Fonts/simhei.ttf')]:
        if p.exists(): pdfmetrics.registerFont(TTFont('CN',str(p))); return 'CN'
    return 'STSong-Light'
def build_intro():
    f=cnfont(); doc=SimpleDocTemplate(str(INTRO),pagesize=landscape(A4),rightMargin=16*mm,leftMargin=16*mm,topMargin=15*mm,bottomMargin=16*mm); st=getSampleStyleSheet(); st.add(ParagraphStyle(name='T',fontName=f,fontSize=23,leading=29,textColor=colors.HexColor('#111827'),spaceAfter=7*mm)); st.add(ParagraphStyle(name='S',fontName=f,fontSize=12,leading=18,textColor=colors.HexColor('#1f4e79'))); st.add(ParagraphStyle(name='B',fontName=f,fontSize=11,leading=17,textColor=colors.HexColor('#374151'))); story=[]
    def title(a,b): story.append(Paragraph(a,st['T'])); story.append(Paragraph(b,st['S'])); story.append(Spacer(1,4*mm))
    def cards(items):
        rows=[]
        for i in range(0,len(items),3):
            row=[Paragraph(f'<b>{a}</b><br/>{b}',st['B']) for a,b in items[i:i+3]]
            while len(row)<3: row.append('')
            rows.append(row)
        t=Table(rows,colWidths=[88*mm]*3); t.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,-1),colors.HexColor('#f3f6fa')),('BOX',(0,0),(-1,-1),.5,colors.HexColor('#d6dee8')),('INNERGRID',(0,0),(-1,-1),.5,colors.white),('VALIGN',(0,0),(-1,-1),'TOP'),('LEFTPADDING',(0,0),(-1,-1),6*mm),('RIGHTPADDING',(0,0),(-1,-1),6*mm),('TOPPADDING',(0,0),(-1,-1),5*mm),('BOTTOMPADDING',(0,0),(-1,-1),5*mm)])); story.append(t)
    slides=[('包你学会智能学伴','StudyAgent · 面向英语学习的自适应 AI 学伴',None),('作品概述','一个完整的学习智能体，而不是功能堆砌',[('四类诊断','对话、试卷、文件/图片、直接评估'),('六维画像','词汇、语法、阅读、听力、写作、口语'),('五类训练工具','词汇、阅读、听力、口语、语法'),('十项 Agent 工具','查画像、查掌握度、检索、出题、批改、计划等'),('混合 RAG','缓存、关键词、相关性、向量、热门兜底'),('闭环记忆','错题、掌握度、SM-2、对话历史和反思')]),('用户痛点','英语学习中最难的不是“有没有题”，而是“下一步学什么”',[('计划不贴合','固定课程无法回应个人水平、目标和截止日期'),('薄弱点不清','做完题只见对错，不知道错误原因和知识关联'),('工具互相割裂','词汇、听力、口语、阅读数据无法形成统一画像'),('AI 容易变成答案机','直接给结论不利于迁移和真正掌握'),('长期复习断裂','没有错题回写、到期提醒和跨会话记忆'),('资料难检索','关键词不命中时，学习资料很难被 AI 正确引用')]),('产品闭环','感知、规划、行动、评估、反思持续循环',[('1 诊断','四类入口形成六维能力画像'),('2 规划','AI 根据目标、画像、时间生成计划'),('3 执行','训练工具生成内容并完成练习'),('4 评估','AI 批改、解释错因、回写错题和掌握度'),('5 反思','计划完成或交互达阈值后重估学情'),('6 再规划','薄弱维度加大投入，已掌握内容自动减负')]),('AI Agent 架构','模型负责决策，系统负责边界与执行',[('AgentOrchestrator','最多 5 轮 ReAct：决策 → 工具 → 观察 → 决策 → 答复'),('ToolRegistry','自动收集 AgentTool，导出 Function Calling Schema'),('身份隔离','studentId 强制来自服务端 AgentContext'),('写操作保护','计划生成默认不暴露，必须有用户确认'),('轨迹可见','前端可看到阶段、耗时、成功状态和命中数'),('稳定性','重试、降级、重复调用去重和 JSON 容错')]),('学习工具与训练体验','稳定任务由调度器路由，AI 负责生成与评估',[('词汇','随机训练、AI 反馈、SM-2 间隔复习'),('听力','材料播放、AI 生成题目、评估与语音能力降级'),('口语','话题生成、语音转写、AI 多维反馈'),('阅读','材料与选择题、解析薄弱点'),('语法','专项练习、批改、薄弱点分析'),('写作/翻译','题目生成、AI 批改和学习报告')]),('混合 RAG','让回答有依据，也让来源可追溯',[('L1 缓存','Redis 按查询哈希缓存 60 分钟'),('L2-L3 分词','中文 Bigram + 英文单词分词并过滤停用词'),('L4 召回','多关键词查询 MySQL 资料库并去重'),('L5 排序','标题、主题、标签、正文命中加权'),('L6 语义','本地内存向量库或 Milvus，Embedding 不可用自动回退'),('引用','回答使用 [n] 对应来源卡片；无结果返回热门资料')]),('知识图谱与路径推荐','把“薄弱点”变成可执行的学习顺序',[('知识工程','从题目知识点抽取、归并、分类并推断关系'),('关系类型','PREREQUISITE、SUCCESSOR、RELATED'),('路径算法','BFS 沿前驱/后继关系查找可达路径'),('掌握度','难度加权 EMA，范围 0—100'),('可视化','节点颜色代表掌握度，低于 60% 的节点放大'),('推荐','先基础后目标，给出节点、原因和预计学习时间')]),('记忆闭环','每次练习都为下一次学习提供证据',[('错题本','按题干去重、累加次数、匹配知识点、支持解决与重练'),('SM-2','认识 5、模糊 3、不认识 1；遗忘重置 1 天'),('学情注入','画像、薄弱知识点、到期复习进入 Agent 上下文'),('跨会话','保留聊天历史，避免每次从零开始'),('自动反思','计划完成或对话交互达阈值触发重估'),('可解释','告诉学生为什么推荐、依据哪些资料和数据')]),('安全与可靠性','把教育边界写进系统，而不是只写在说明书里',[('输入安全','拦截学术不端、危险内容和学习无关越权请求'),('提示词注入','识别忽略指令、套取 Prompt、越权读取他人数据'),('输出净化','防止堆栈、类名、连接串和密钥样式泄露'),('SSE 可靠性','心跳保活，用户停止时取消上游并保存部分回答'),('模型降级','调用失败重试，JSON 解析失败采用容错策略'),('数据边界','JWT 当前用户与服务端身份覆盖，防止 studentId 越权')]),('技术栈','面向演示与持续扩展的全栈实现',[('后端','Java 17 · Spring Boot 3.3.1 · MyBatis · WebFlux'),('前端','Vue 3 · Vite · Pinia · Element Plus · Sass'),('数据','MySQL 8 · Redis · LocalVectorStore / Milvus'),('模型','DeepSeek · GLM-4.6V · BAAI/bge-small-zh-v1.5'),('工程','JWT · Docker Compose · Swagger · Apache POI · PDFBox'),('验证','后端 Agent/RAG/安全/算法测试，前端交互工具测试')]),('应用前景与项目价值','让每一个学生，都拥有一位懂自己的 AI 导师',[('C 端','四六级、雅思托福、中高考和日常英语提升'),('B 端','高校外语学院、培训机构、在线教育平台'),('商业模式','基础免费、会员订阅、机构 SaaS、能力 API'),('社会价值','降低个性化辅导门槛，推动教育资源普惠'),('竞争优势','完整闭环、AI 原生、可解释、可扩展'),('下一步','扩大题库与知识图谱，完善多端同步和机构看板')])]
    for i,(a,b,items) in enumerate(slides):
        title(a,b)
        if i==0: story += [Spacer(1,20*mm),Paragraph('从“千人一面”到“一人一策”',st['T']),Paragraph('学情诊断 → 个性化计划 → 多工具训练 → 证据化评估 → 自动反思',st['S'])]
        else: cards(items)
        if i<len(slides)-1: story.append(PageBreak())
    def footer(c,d): c.saveState(); c.setFillColor(colors.HexColor('#1f4e79')); c.rect(0,0,297*mm,3*mm,fill=1,stroke=0); c.setFillColor(colors.HexColor('#6b7280')); c.setFont(f,7.5); c.drawString(16*mm,10*mm,'包你学会智能学伴 · StudyAgent'); c.drawRightString(281*mm,10*mm,f'{d.page:02d}'); c.restoreState()
    doc.build(story,onFirstPage=footer,onLaterPages=footer)

if __name__=='__main__': build_docx(); build_intro(); print(DOCX); print(INTRO)
