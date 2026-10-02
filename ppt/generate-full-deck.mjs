import PptxGenJS from "pptxgenjs";

// ============================================================
// 「包你学会智能学伴」全面介绍 PPT
// 视觉系统：深色封面/结尾 + 白底正文 + 能力色块
// 涵盖：作品信息 · 背景 · 核心技术 · 创新点 · 应用前景
// ============================================================

const pptx = new PptxGenJS();
pptx.defineLayout({ name: "WIDE", width: 13.333, height: 7.5 });
pptx.layout = "WIDE";
pptx.author = "包你满意队";
pptx.subject = "包你学会智能学伴 - 项目介绍";

// ---- 设计令牌 ----
const FONT = "Microsoft YaHei";
const INK   = "0F172A";
const MUTED = "475569";
const FAINT = "94A3B8";
const LINE  = "E2E8F0";
const SURFACE = "FFFFFF";
const SOFT  = "F1F5F9";
const NAVY  = "0F172A";
const BLUE  = "2557E0";
const TEAL  = "0E9384";
const ORANGE = "F07A00";
const RED   = "D90429";
const GREEN = "16A34A";

// ---- 页面几何 ----
const PW = 13.333;
const PH = 7.5;
const M = 0.9;
const CW = PW - M * 2;
const TOTAL = 17;

// ============================================================
// 基元
// ============================================================
function addSlide(bg = SURFACE) {
  const s = pptx.addSlide();
  s.background = { color: bg };
  return s;
}

function addRect(s, { x, y, w, h, fill = "FFFFFF", line = null, lineW = 1, radius = 0 }) {
  s.addShape(pptx.ShapeType.roundRect, {
    x, y, w, h,
    fill: { color: fill },
    line: line ? { color: line, width: lineW } : { type: "none" },
    rectRadius: radius,
  });
}

function addHairline(s, y, x = M, w = CW, color = LINE) {
  s.addShape(pptx.ShapeType.rect, { x, y, w, h: 0.012, fill: { color }, line: { type: "none" } });
}

function addText(s, text, opts = {}) {
  s.addText(text, {
    x: M, y: 0, w: CW, h: 0.4,
    fontFace: FONT, fontSize: 16, color: INK, align: "left", valign: "middle",
    ...opts,
  });
}

function addFooter(s, page, dark = false) {
  const c = dark ? "94A3B8" : FAINT;
  addHairline(s, 7.02, M, CW, dark ? "334155" : LINE);
  addText(s, "包你学会智能学伴 · StudyAgent", {
    x: M, y: 7.08, w: 5.5, h: 0.3, fontSize: 11, color: c, align: "left",
  });
  addText(s, `${String(page).padStart(2, "0")} / ${TOTAL}`, {
    x: PW - M - 1.6, y: 7.08, w: 1.6, h: 0.3, fontSize: 11, color: c, align: "right", margin: 0, wrap: false,
  });
}

function addHeader(s, eyebrow, title, accent = BLUE, sub = null) {
  addRect(s, { x: M, y: 0.55, w: 0.34, h: 0.34, fill: accent, radius: 0.06 });
  addText(s, eyebrow, {
    x: M + 0.5, y: 0.52, w: CW - 0.5, h: 0.4, fontSize: 14, color: accent,
    bold: true, align: "left", charSpacing: 2,
  });
  addText(s, title, {
    x: M, y: 1.0, w: CW, h: 0.85, fontSize: 36, color: INK, bold: true, align: "left",
  });
  if (sub) {
    addText(s, sub, {
      x: M, y: 1.82, w: CW, h: 0.4, fontSize: 15, color: MUTED, align: "left",
    });
  }
}

function addChip(s, text, { x, y, w = 0.6, h = 0.6, fontSize = 22, color = INK, fill = SOFT, bold = true, align = "center" } = {}) {
  addRect(s, { x, y, w, h, fill, radius: 0.08 });
  addText(s, text, { x, y, w, h, fontSize, color, bold, align, valign: "middle", margin: 0, wrap: false });
}

function addArrow(s, direction, { x, y, w, h, color = "CBD5E1" }) {
  const t = { right: pptx.ShapeType.rightArrow, down: pptx.ShapeType.downArrow, left: pptx.ShapeType.leftArrow }[direction];
  s.addShape(t, { x, y, w, h, fill: { color }, line: { type: "none" } });
}

// ============================================================
// 01 封面（深色）
// ============================================================
function slideCover() {
  const s = addSlide(NAVY);

  addRect(s, { x: M, y: 1.15, w: 0.4, h: 0.18, fill: BLUE });
  addText(s, "2026 全球校园人工智能算法精英大赛 · 算法创新赛 ·「AI+软件创新」", {
    x: M + 0.56, y: 1.0, w: 10.5, h: 0.45, fontSize: 14, color: "E2E8F0", bold: true, align: "left", charSpacing: 1,
  });

  addText(s, "包你学会智能学伴", {
    x: M, y: 1.85, w: CW, h: 1.5, fontSize: 72, color: SURFACE, bold: true, align: "left", charSpacing: 2,
  });
  addText(s, "StudyAgent", {
    x: M + 0.05, y: 3.3, w: 6, h: 0.6, fontSize: 22, color: "94A3B8", bold: true, align: "left", charSpacing: 5,
  });

  addHairline(s, 4.1, M + 0.05, 8.0, "334155");
  addText(s, "基于多智能体协同与知识图谱的自适应英语学习平台", {
    x: M, y: 4.35, w: CW, h: 0.55, fontSize: 24, color: SURFACE, align: "left",
  });
  addText(s, "从「千人一面」到「一人一策」的英语 AI 私教", {
    x: M, y: 4.95, w: CW, h: 0.45, fontSize: 16, color: "E2E8F0", align: "left",
  });

  const swatches = [BLUE, TEAL, ORANGE, RED];
  const labels = ["学情诊断", "路径规划", "实时干预", "记忆反思"];
  const sw = 2.7, gap = 0.3, y0 = 5.75;
  swatches.forEach((c, i) => {
    const x = M + i * (sw + gap);
    addRect(s, { x, y: y0, w: sw, h: 0.5, fill: c, radius: 0.08 });
    addText(s, labels[i], { x, y: y0, w: sw, h: 0.5, fontSize: 15, color: SURFACE, bold: true, align: "center", valign: "middle" });
  });

  addText(s, "参赛团队 · 包你满意队", { x: M, y: 6.65, w: 6, h: 0.36, fontSize: 14, color: "E2E8F0", align: "left" });
  addText(s, "2026.09", { x: PW - M - 3, y: 6.65, w: 3, h: 0.36, fontSize: 14, color: "94A3B8", align: "right", margin: 0, wrap: false });
}

// ============================================================
// 02 作品概述
// ============================================================
function slideOverview() {
  const s = addSlide();
  addHeader(s, "OVERVIEW · 作品概述", "一个完整的学习智能体，而非功能堆砌", BLUE);

  // 左侧定位
  addRect(s, { x: M, y: 2.2, w: 5.5, h: 2.35, fill: SOFT, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: M, y: 2.2, w: 0.12, h: 2.35, fill: BLUE });
  addText(s, "核心定位", { x: M + 0.45, y: 2.45, w: 4.5, h: 0.4, fontSize: 16, color: BLUE, bold: true, align: "left" });
  addText(s, [
    { text: "一个具备 ", options: { color: INK } },
    { text: "「规划·记忆·工具·反思」", options: { color: BLUE, bold: true } },
    { text: " 四件套的英语学习智能体。", options: { color: INK } },
  ], { x: M + 0.45, y: 2.95, w: 4.8, h: 0.85, fontSize: 17, align: "left", valign: "top" });
  addText(s, "从学情诊断到路径规划，从实时干预到记忆反思，\n形成一个持续自我优化的完整闭环。", {
    x: M + 0.45, y: 3.75, w: 4.8, h: 0.7, fontSize: 13, color: MUTED, align: "left", valign: "top",
  });

  // 右侧关键数据
  const rx = 6.8, rw = 5.63;
  addText(s, "关键数据", { x: rx, y: 2.25, w: 4, h: 0.4, fontSize: 16, color: INK, bold: true, align: "left" });
  const stats = [
    { n: "6", l: "学习智能体", c: BLUE },
    { n: "4", l: "学情诊断方式", c: TEAL },
    { n: "25+", l: "前端页面", c: ORANGE },
    { n: "18", l: "数据实体", c: RED },
    { n: "6", l: "RAG 检索层级", c: BLUE },
    { n: "2000+", l: "词汇题库", c: TEAL },
  ];
  const sw = (rw - 0.3) / 3, sh = 1.05, sy = 2.75;
  stats.forEach((st, i) => {
    const col = i % 3, row = Math.floor(i / 3);
    const x = rx + col * (sw + 0.15);
    const y = sy + row * (sh + 0.2);
    addRect(s, { x, y, w: sw, h: sh, fill: SURFACE, line: LINE, lineW: 1, radius: 0.08 });
    addText(s, st.n, { x, y: y + 0.1, w: sw, h: 0.55, fontSize: 34, color: st.c, bold: true, align: "center", valign: "middle", margin: 0, wrap: false });
    addText(s, st.l, { x, y: y + 0.65, w: sw, h: 0.32, fontSize: 13, color: MUTED, align: "center", valign: "middle" });
  });

  // 底部闭环一句话
  addRect(s, { x: M, y: 5.05, w: CW, h: 1.55, fill: NAVY, radius: 0.1 });
  addText(s, "端到端学习闭环", { x: M + 0.5, y: 5.25, w: 5, h: 0.35, fontSize: 14, color: "60A5FA", bold: true, align: "left", charSpacing: 1 });
  const chain = [
    { t: "诊断", c: BLUE },
    { t: "规划", c: TEAL },
    { t: "执行", c: ORANGE },
    { t: "评估", c: RED },
    { t: "反思", c: "60A5FA" },
  ];
  const bw = 1.85, bg = 0.35, by = 5.75;
  chain.forEach((item, i) => {
    const x = M + 0.5 + i * (bw + bg);
    addText(s, item.t, { x, y: by, w: bw, h: 0.5, fontSize: 20, color: item.c, bold: true, align: "center", valign: "middle" });
    if (i < chain.length - 1) addText(s, "→", { x: x + bw, y: by, w: bg, h: 0.5, fontSize: 18, color: "475569", align: "center", valign: "middle" });
  });
  addText(s, "再诊断", { x: M + 0.5 + 5 * (bw + bg) - 0.1, y: by, w: 1.2, h: 0.5, fontSize: 20, color: "60A5FA", bold: true, align: "left", valign: "middle" });

  addFooter(s, 2);
}

// ============================================================
// 03 项目背景
// ============================================================
function slideBackground() {
  const s = addSlide();
  addHeader(s, "BACKGROUND · 项目背景", "传统英语学习，为什么「千人一面」？", BLUE);

  const pains = [
    { k: "功能分散", d: "背单词、听力、口语分散在不同 App，数据互不相通，无法形成统一学情画像", c: BLUE },
    { k: "缺乏个性化", d: "学习计划千篇一律，不因个体水平差异调整，薄弱项得不到针对性强化", c: TEAL },
    { k: "无持续跟踪", d: "学情数据无沉淀，缺乏对学生的长期记忆，每次学习都是「从零开始」", c: ORANGE },
    { k: "反馈滞后", d: "做完题只看对错，不知「为什么错、怎么改」，AI 仅用于答疑而非辅导", c: RED },
  ];
  const cw = (CW - 3 * 0.3) / 4;
  const y = 2.35, h = 3.0;
  pains.forEach((p, i) => {
    const x = M + i * (cw + 0.3);
    addRect(s, { x, y, w: cw, h, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
    addRect(s, { x, y, w: cw, h: 0.16, fill: p.c });
    addChip(s, String(i + 1).padStart(2, "0"), { x: x + 0.22, y: y + 0.42, w: 0.66, h: 0.66, fontSize: 22, color: p.c });
    addText(s, p.k, { x: x + 0.22, y: y + 1.3, w: cw - 0.44, h: 0.5, fontSize: 22, color: INK, bold: true, align: "left" });
    addText(s, p.d, { x: x + 0.22, y: y + 1.92, w: cw - 0.44, h: 0.95, fontSize: 13, color: MUTED, align: "left", valign: "top" });
  });

  addRect(s, { x: M, y: 5.7, w: CW, h: 1.05, fill: NAVY, radius: 0.1 });
  addText(s, "大模型 Agent 的出现，让我们第一次有能力做一个", {
    x: M + 0.5, y: 5.85, w: CW - 1.0, h: 0.4, fontSize: 18, color: SURFACE, align: "left",
  });
  addText(s, [
    { text: "「既懂知识、又懂学生」", options: { color: "60A5FA", bold: true } },
    { text: " 的英语学伴 —— 这就是「包你学会智能学伴」的出发点。", options: { color: SURFACE } },
  ], { x: M + 0.5, y: 6.28, w: CW - 1.0, h: 0.4, fontSize: 18, align: "left" });

  addFooter(s, 3);
}

// ============================================================
// 04 作品信息
// ============================================================
function slideInfo() {
  const s = addSlide();
  addHeader(s, "INFO · 作品信息", "团队 · 角色 · 技术规模", BLUE);

  // 左：基本信息
  const lx = M, lw = 5.5;
  addRect(s, { x: lx, y: 2.2, w: lw, h: 4.55, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: lx, y: 2.2, w: lw, h: 0.16, fill: BLUE });
  addText(s, "基本信息", { x: lx + 0.35, y: 2.45, w: 4.5, h: 0.4, fontSize: 18, color: INK, bold: true, align: "left" });

  const infoRows = [
    ["作品名称", "包你学会智能学伴（StudyAgent）"],
    ["项目性质", "大学生创新创业竞赛作品 · AI+软件创新"],
    ["参赛团队", "包你满意队"],
    ["项目负责人", "区伟轩（全栈架构师）"],
    ["开发角色", "后端 + 前端 独立完成"],
    ["提交日期", "2026 年 8 月"],
  ];
  infoRows.forEach((r, i) => {
    const y = 3.05 + i * 0.62;
    addText(s, r[0], { x: lx + 0.35, y, w: 1.8, h: 0.4, fontSize: 14, color: MUTED, bold: true, align: "left", valign: "middle" });
    addText(s, r[1], { x: lx + 2.15, y, w: lw - 2.5, h: 0.4, fontSize: 14, color: INK, align: "left", valign: "middle" });
    if (i < infoRows.length - 1) addHairline(s, y + 0.5, lx + 0.35, lw - 0.7);
  });

  // 右：技术规模
  const rx = 6.8, rw = 5.63;
  addRect(s, { x: rx, y: 2.2, w: rw, h: 4.55, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: rx, y: 2.2, w: rw, h: 0.16, fill: TEAL });
  addText(s, "技术规模", { x: rx + 0.35, y: 2.45, w: 4.5, h: 0.4, fontSize: 18, color: INK, bold: true, align: "left" });

  const techRows = [
    { cat: "后端架构", val: "Spring Boot 3.3 · MyBatis · 7 Controllers · 18 Entities", c: BLUE },
    { cat: "前端架构", val: "Vue 3 · Vite · Pinia · 25+ Pages · 7 API Modules", c: TEAL },
    { cat: "AI 模型", val: "DeepSeek (LLM) · GLM-4.6V (视觉) · BGE (Embedding)", c: ORANGE },
    { cat: "数据存储", val: "MySQL 8.0 · Redis · Milvus 向量数据库", c: RED },
    { cat: "智能体", val: "6 个 LearningTool · FunctionDispatcher 统一调度", c: BLUE },
    { cat: "文档解析", val: "Apache POI · PDFBox · 支持 docx/pdf/txt/图片", c: TEAL },
  ];
  techRows.forEach((r, i) => {
    const y = 3.05 + i * 0.62;
    addRect(s, { x: rx + 0.35, y: y + 0.08, w: 0.1, h: 0.36, fill: r.c });
    addText(s, r.cat, { x: rx + 0.55, y, w: 1.6, h: 0.5, fontSize: 13, color: MUTED, bold: true, align: "left", valign: "middle" });
    addText(s, r.val, { x: rx + 2.15, y, w: rw - 2.5, h: 0.5, fontSize: 13, color: INK, align: "left", valign: "middle" });
    if (i < techRows.length - 1) addHairline(s, y + 0.58, rx + 0.35, rw - 0.7);
  });

  addFooter(s, 4);
}

// ============================================================
// 05 产品闭环总览
// ============================================================
function slideLoop() {
  const s = addSlide();
  addHeader(s, "LOOP · 产品闭环", "一条持续自我优化的闭环", BLUE);

  const stages = [
    { en: "感知 · Perception", cn: "学情诊断", d: "构建六维画像", detail: "4 种诊断方式 · 六维能力评分", c: BLUE },
    { en: "规划 · Planning", cn: "路径规划", d: "生成个性化计划", detail: "AI 生成 · 知识图谱路径推荐", c: TEAL },
    { en: "行动 · Action", cn: "工具执行", d: "七类练习工具", detail: "词汇/听力/口语/阅读/语法/写作/翻译", c: ORANGE },
    { en: "反思 · Reflection", cn: "记忆反思", d: "重诊断再规划", detail: "聚合学习记录 · 画像更新 · 再规划", c: RED },
  ];
  const bw = 2.55, gap = 0.32, y = 2.35, bh = 3.05;
  stages.forEach((st, i) => {
    const x = M + i * (bw + gap);
    addRect(s, { x, y, w: bw, h: bh, fill: SURFACE, line: st.c, lineW: 2, radius: 0.1 });
    addRect(s, { x, y, w: bw, h: 0.18, fill: st.c });
    addText(s, st.en, { x: x + 0.26, y: y + 0.45, w: bw - 0.52, h: 0.4, fontSize: 13, color: st.c, bold: true, align: "left", charSpacing: 1 });
    addText(s, st.cn, { x: x + 0.26, y: y + 0.95, w: bw - 0.52, h: 0.65, fontSize: 30, color: INK, bold: true, align: "left" });
    addText(s, st.d, { x: x + 0.26, y: y + 1.7, w: bw - 0.52, h: 0.4, fontSize: 15, color: MUTED, align: "left" });
    addHairline(s, y + 2.2, x + 0.26, bw - 0.52);
    addText(s, st.detail, { x: x + 0.26, y: y + 2.32, w: bw - 0.52, h: 0.55, fontSize: 12, color: MUTED, align: "left", valign: "top" });
    addText(s, String(i + 1).padStart(2, "0"), { x: x + bw - 0.9, y: y + bh - 0.6, w: 0.7, h: 0.46, fontSize: 24, color: st.c, bold: true, align: "right", margin: 0, wrap: false });
    if (i < stages.length - 1) addArrow(s, "right", { x: x + bw + 0.02, y: y + bh / 2 - 0.22, w: 0.3, h: 0.44, color: "CBD5E1" });
  });

  addRect(s, { x: M, y: 5.65, w: CW, h: 1.0, fill: NAVY, radius: 0.1 });
  addText(s, "↺ 计划全部完成 → 自动反思重诊断 → 回到第一步", {
    x: M, y: 5.75, w: CW, h: 0.4, fontSize: 18, color: "60A5FA", bold: true, align: "center",
  });
  addText(s, "薄弱项不断补强 · 已掌握的自动减负 · 系统「越用越懂你」", {
    x: M, y: 6.2, w: CW, h: 0.35, fontSize: 14, color: "94A3B8", align: "center",
  });

  addFooter(s, 5);
}

// ============================================================
// 06 核心技术①: 多智能体协同架构
// ============================================================
function slideMultiAgent() {
  const s = addSlide();
  addHeader(s, "核心技术 01", "多智能体协同架构 · FunctionDispatcher 调度模式", BLUE, "策略模式 + 统一调度器，新增学习类型零侵入接入");

  // 左：架构说明
  const lx = M, lw = 4.6;
  addRect(s, { x: lx, y: 2.25, w: lw, h: 4.5, fill: SOFT, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: lx, y: 2.25, w: 0.12, h: 4.5, fill: BLUE });
  addText(s, "设计理念", { x: lx + 0.45, y: 2.5, w: 3.5, h: 0.4, fontSize: 16, color: BLUE, bold: true, align: "left" });
  addText(s, "每个学习任务类型对应一个独立的 LearningTool 实现类，通过统一调度器分发。", {
    x: lx + 0.45, y: 3.0, w: lw - 0.8, h: 0.95, fontSize: 14, color: INK, align: "left", valign: "top",
  });
  addHairline(s, 3.95, lx + 0.45, lw - 0.8);
  addText(s, "扩展方式", { x: lx + 0.45, y: 4.1, w: 3.5, h: 0.4, fontSize: 14, color: BLUE, bold: true, align: "left" });
  addText(s, "新增学习类型只需实现 prepare() 和 evaluate() 两个方法，零侵入接入调度器。", {
    x: lx + 0.45, y: 4.55, w: lw - 0.8, h: 0.85, fontSize: 14, color: INK, align: "left", valign: "top",
  });
  addHairline(s, 5.4, lx + 0.45, lw - 0.8);
  addText(s, "核心接口", { x: lx + 0.45, y: 5.55, w: 3.5, h: 0.4, fontSize: 14, color: BLUE, bold: true, align: "left" });
  addText(s, "interface LearningTool {\n  prepare() // 生成内容\n  evaluate() // AI 评估\n}", {
    x: lx + 0.45, y: 6.0, w: lw - 0.8, h: 0.65, fontSize: 12, color: MUTED, align: "left", valign: "top", fontFace: "Consolas",
  });

  // 右：6 大工具
  const rx = 5.9, rw = 6.53;
  addText(s, "六大学习智能体", { x: rx, y: 2.3, w: 4.5, h: 0.4, fontSize: 16, color: INK, bold: true, align: "left" });
  const tools = [
    { n: "1", t: "VocabularyTool", d: "单词记忆训练 + AI 个性化反馈与薄弱点分析", c: BLUE },
    { n: "2", t: "ListeningTool", d: "AI 生成听力题 + Web Speech API 转写 + AI 评估", c: TEAL },
    { n: "3", t: "SpeakingTool", d: "AI 生成口语话题 + 语音转写 + AI 四维评分", c: ORANGE },
    { n: "4", t: "ReadingTool", d: "AI 生成阅读材料 + 5 道选择题 + AI 解析", c: RED },
    { n: "5", t: "GrammarTool", d: "AI 生成语法练习 + 评估 + 薄弱点分析", c: BLUE },
    { n: "6", t: "WritingTool", d: "AI 生成写作题目 + AI 批改作业文件", c: TEAL },
  ];
  const tw = (rw - 0.3) / 2, th = 1.95, ty = 2.8;
  tools.forEach((t, i) => {
    const col = i % 2, row = Math.floor(i / 2);
    const x = rx + col * (tw + 0.3);
    const y = ty + row * (th + 0.18);
    addRect(s, { x, y, w: tw, h: th, fill: SURFACE, line: LINE, lineW: 1, radius: 0.08 });
    addRect(s, { x, y, w: 0.1, h: th, fill: t.c });
    addChip(s, t.n, { x: x + 0.28, y: y + 0.28, w: 0.5, h: 0.5, fontSize: 16, color: t.c });
    addText(s, t.t, { x: x + 0.92, y: y + 0.28, w: tw - 1.1, h: 0.5, fontSize: 16, color: INK, bold: true, align: "left", valign: "middle" });
    addText(s, t.d, { x: x + 0.28, y: y + 0.92, w: tw - 0.56, h: 0.9, fontSize: 12.5, color: MUTED, align: "left", valign: "top" });
  });

  addFooter(s, 6);
}

// ============================================================
// 07 核心技术②: AI 学情诊断
// ============================================================
function slideDiagnosis() {
  const s = addSlide();
  addHeader(s, "核心技术 02", "AI 学情诊断 · 像老师一样主动发问", BLUE, "四种诊断方式 · 六维能力画像");

  // 左：四种诊断方式
  const lx = M, lw = 5.3;
  addRect(s, { x: lx, y: 2.15, w: lw, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addText(s, "四种诊断方式", { x: lx + 0.34, y: 2.45, w: 4.5, h: 0.4, fontSize: 17, color: BLUE, bold: true, align: "left" });
  const modes = [
    { n: "1", t: "引导式对话诊断", d: "7 阶段状态机驱动，AI 引导式提问收集学情", c: BLUE },
    { n: "2", t: "试卷测试诊断", d: "按 30% 简单 / 50% 中等 / 20% 困难自动组卷", c: TEAL },
    { n: "3", t: "文件 / 图片诊断", d: "GLM-4.6V OCR 识别 + DeepSeek 六维评分", c: ORANGE },
    { n: "4", t: "直接评估", d: "上传材料 + 文字描述 → AI 综合评估", c: RED },
  ];
  modes.forEach((m, i) => {
    const y = 3.05 + i * 0.93;
    addChip(s, m.n, { x: lx + 0.34, y, w: 0.5, h: 0.5, fontSize: 16, color: m.c });
    addText(s, m.t, { x: lx + 1.0, y: y - 0.03, w: 4.0, h: 0.36, fontSize: 15, color: INK, bold: true, align: "left" });
    addText(s, m.d, { x: lx + 1.0, y: y + 0.34, w: 3.95, h: 0.4, fontSize: 12, color: MUTED, align: "left", valign: "top" });
  });

  // 右：六维画像
  const rx = 6.55, rw = 5.88;
  addRect(s, { x: rx, y: 2.15, w: rw, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addText(s, "六维能力画像", { x: rx + 0.34, y: 2.45, w: 3.5, h: 0.4, fontSize: 17, color: BLUE, bold: true, align: "left" });
  addText(s, "听力 40 分 · 薄弱项", { x: rx + 2.9, y: 2.45, w: 2.7, h: 0.4, fontSize: 13, color: RED, bold: true, align: "right" });

  const dims = [
    { label: "词汇", score: 78, weak: false },
    { label: "语法", score: 64, weak: false },
    { label: "阅读", score: 71, weak: false },
    { label: "听力", score: 40, weak: true },
    { label: "写作", score: 58, weak: false },
    { label: "口语", score: 52, weak: false },
  ];
  const ly = 3.0, lrow = 0.6;
  dims.forEach((d, i) => {
    const y = ly + i * lrow;
    const color = d.weak ? RED : BLUE;
    addText(s, d.label, { x: rx + 0.34, y, w: 1.1, h: lrow - 0.1, fontSize: 14, color: d.weak ? RED : INK, bold: d.weak, align: "left", valign: "middle" });
    addRect(s, { x: rx + 1.5, y: y + (lrow - 0.1) / 2 - 0.1, w: 3.4, h: 0.2, fill: SOFT });
    addRect(s, { x: rx + 1.5, y: y + (lrow - 0.1) / 2 - 0.1, w: 3.4 * d.score / 100, h: 0.2, fill: color });
    addText(s, `${d.score}`, { x: rx + 5.0, y, w: 0.7, h: lrow - 0.1, fontSize: 14, color: color, bold: true, align: "right", valign: "middle", margin: 0, wrap: false });
  });

  addFooter(s, 7);
}

// ============================================================
// 08 核心技术③: AI 知识图谱自动构建
// ============================================================
function slideKnowledgeGraph() {
  const s = addSlide();
  addHeader(s, "核心技术 03", "AI 知识图谱自动构建 · 非人工录入", TEAL, "抽取 → 关系推断 → 题目关联 三段式 AI 流水线");

  const steps = [
    {
      n: "01", t: "知识点抽取", c: BLUE,
      d: "从题库收集所有知识点 → 按 30 个/批提交 AI → 归并同义词、分类（语法/词汇/技能/策略）、评估难度 1-5",
      detail: "「一般过去式」→「一般过去时」",
    },
    {
      n: "02", t: "关系推断", c: TEAL,
      d: "按 25 个/批提交 AI → 推断前驱（先学）和相关边 → 自动推导反向后继边 → 唯一前驱即父节点",
      detail: "PREREQUISITE + RELATED 边",
    },
    {
      n: "03", t: "题目关联", c: ORANGE,
      d: "按名称长度降序精确匹配 + 文本包含匹配 → 写入题库 knowledge_graph_id 字段",
      detail: "题目 ↔ 知识点双向关联",
    },
  ];
  const cw = (CW - 2 * 0.3) / 3;
  const y = 2.35, h = 3.15;
  steps.forEach((st, i) => {
    const x = M + i * (cw + 0.3);
    addRect(s, { x, y, w: cw, h, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
    addRect(s, { x, y, w: cw, h: 0.18, fill: st.c });
    addText(s, st.n, { x: x + 0.3, y: y + 0.5, w: 1.5, h: 0.55, fontSize: 28, color: st.c, bold: true, align: "left", margin: 0, wrap: false });
    addText(s, st.t, { x: x + 0.3, y: y + 1.15, w: cw - 0.6, h: 0.45, fontSize: 20, color: INK, bold: true, align: "left" });
    addText(s, st.d, { x: x + 0.3, y: y + 1.7, w: cw - 0.6, h: 0.9, fontSize: 12.5, color: MUTED, align: "left", valign: "top" });
    addHairline(s, y + 2.6, x + 0.3, cw - 0.6);
    addText(s, st.detail, { x: x + 0.3, y: y + 2.7, w: cw - 0.6, h: 0.35, fontSize: 12, color: st.c, bold: true, align: "left" });
    if (i < steps.length - 1) addArrow(s, "right", { x: x + cw + 0.02, y: y + h / 2 - 0.18, w: 0.28, h: 0.36, color: "CBD5E1" });
  });

  // 底部：BFS 路径推荐
  addRect(s, { x: M, y: 5.8, w: CW, h: 0.95, fill: NAVY, radius: 0.1 });
  addText(s, "BFS 双向遍历算法", { x: M + 0.5, y: 5.92, w: 3, h: 0.35, fontSize: 14, color: "60A5FA", bold: true, align: "left", charSpacing: 1 });
  addText(s, "从已掌握知识到薄弱知识的最短学习路径 · 按难度升序排列 · 先易后难", {
    x: M + 0.5, y: 6.3, w: CW - 1.0, h: 0.35, fontSize: 14, color: SURFACE, align: "left",
  });

  addFooter(s, 8);
}

// ============================================================
// 09 核心技术④: 六层递进 RAG 检索
// ============================================================
function slideRAG() {
  const s = addSlide();
  addHeader(s, "核心技术 04", "六层递进式 RAG 语义检索", TEAL, "缓存 → 分词 → 关键词 → 评分 → 向量 → 兜底");

  const layers = [
    { lv: "L1", t: "Redis 缓存", d: "按查询内容哈希缓存，60 分钟 TTL", c: BLUE },
    { lv: "L2", t: "中文 Bigram 分词", d: "「虚拟语气」→「虚拟」+「语气」，过滤停用词", c: TEAL },
    { lv: "L3", t: "英文单词分词", d: "按空格和标点切分，保留长度≥3 的单词", c: ORANGE },
    { lv: "L4", t: "多关键词检索", d: "每个关键词独立查询 MySQL，结果去重合并", c: RED },
    { lv: "L5", t: "多维相关性评分", d: "标题命中=5 · 主题=3 · 标签=3 · 内容=1 + 使用次数加权", c: BLUE },
    { lv: "L6", t: "Milvus 向量检索", d: "384 维向量余弦相似度（可选启用）", c: TEAL },
  ];
  const cw = (CW - 0.3) / 2;
  const ch = 1.35;
  const gy = 2.35;
  layers.forEach((l, i) => {
    const col = i % 2, row = Math.floor(i / 2);
    const x = M + col * (cw + 0.3);
    const y = gy + row * (ch + 0.18);
    addRect(s, { x, y, w: cw, h: ch, fill: SURFACE, line: LINE, lineW: 1, radius: 0.08 });
    addRect(s, { x, y, w: 0.1, h: ch, fill: l.c });
    addText(s, l.lv, { x: x + 0.32, y: y + 0.15, w: 0.8, h: 0.45, fontSize: 20, color: l.c, bold: true, align: "left", valign: "middle", margin: 0, wrap: false });
    addText(s, l.t, { x: x + 1.25, y: y + 0.15, w: cw - 1.5, h: 0.45, fontSize: 16, color: INK, bold: true, align: "left", valign: "middle" });
    addText(s, l.d, { x: x + 1.25, y: y + 0.65, w: cw - 1.5, h: 0.55, fontSize: 12.5, color: MUTED, align: "left", valign: "top" });
  });

  // 兜底
  addRect(s, { x: M, y: 5.4, w: CW, h: 1.25, fill: SOFT, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: M, y: 5.4, w: 0.12, h: 1.25, fill: RED });
  addText(s, "兜底策略", { x: M + 0.5, y: 5.55, w: 3, h: 0.35, fontSize: 14, color: RED, bold: true, align: "left" });
  addText(s, "当 L1-L6 均返回零结果时，自动返回最近发布的前 K 篇热门学习材料，确保用户始终有内容可学。", {
    x: M + 0.5, y: 5.95, w: CW - 1.0, h: 0.5, fontSize: 14, color: INK, align: "left",
  });

  addFooter(s, 9);
}

// ============================================================
// 10 核心技术⑤: 反思闭环自适应
// ============================================================
function slideReflect() {
  const s = addSlide();
  addHeader(s, "核心技术 05", "反思闭环 · 越用越懂你的自适应机制", RED, "计划完成 → 自动重诊断 → 画像更新 → 再规划");

  // 左：长期记忆
  const lx = M, lw = 5.45;
  addRect(s, { x: lx, y: 2.15, w: lw, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: lx, y: 2.15, w: 0.12, h: 4.6, fill: RED });
  addText(s, "长期记忆四层存储", { x: lx + 0.4, y: 2.45, w: 4.5, h: 0.4, fontSize: 17, color: RED, bold: true, align: "left" });
  const mem = [
    { t: "对话记忆", d: "chat_history · Redis 缓存 + MySQL 落库", c: RED },
    { t: "学情画像", d: "student_profile · 六维分数快照", c: BLUE },
    { t: "学习记录", d: "learning_record · 每次练习结果与 AI 反馈", c: TEAL },
    { t: "知识点掌握度", d: "student_knowledge_mastery · 0-100 分值", c: ORANGE },
  ];
  mem.forEach((m, i) => {
    const y = 3.1 + i * 0.92;
    addChip(s, String(i + 1), { x: lx + 0.4, y: y + 0.02, w: 0.46, h: 0.46, fontSize: 15, color: m.c });
    addText(s, m.t, { x: lx + 1.0, y: y - 0.02, w: 4.1, h: 0.38, fontSize: 16, color: INK, bold: true, align: "left" });
    addText(s, m.d, { x: lx + 1.0, y: y + 0.36, w: 4.2, h: 0.4, fontSize: 12, color: MUTED, align: "left" });
  });

  // 右：反思闭环
  const rx = 6.65, rw = 5.78;
  addRect(s, { x: rx, y: 2.15, w: rw, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addText(s, "反思闭环触发流程", { x: rx + 0.4, y: 2.45, w: 4.5, h: 0.4, fontSize: 17, color: RED, bold: true, align: "left" });
  const steps = [
    "计划全部任务完成（自动检测）",
    "聚合最近 30 条学习记录",
    "重算知识点掌握度（平均 + Top8 薄弱）",
    "AI 重新评估学情（限定 5-15 分调整幅度）",
    "更新画像（source=REFLECTION，未评估字段保留旧值）",
    "生成下一轮更精准的学习计划",
  ];
  steps.forEach((st, i) => {
    const y = 3.0 + i * 0.63;
    addChip(s, String(i + 1).padStart(2, "0"), { x: rx + 0.4, y, w: 0.5, h: 0.5, fontSize: 14, color: RED });
    addText(s, st, { x: rx + 1.05, y: y - 0.02, w: rw - 1.4, h: 0.5, fontSize: 13.5, color: INK, align: "left", valign: "middle" });
    if (i < steps.length - 1) addText(s, "↓", { x: rx + 0.55, y: y + 0.48, w: 0.3, h: 0.2, fontSize: 12, color: FAINT, align: "center" });
  });

  addFooter(s, 10);
}

// ============================================================
// 11 核心技术⑥: 多模型统一网关
// ============================================================
function slideModelGateway() {
  const s = addSlide();
  addHeader(s, "核心技术 06", "多模型统一网关 · 统一管理所有 AI 调用", BLUE, "DeepSeek + 智谱 GLM-4V + BGE Embedding + Milvus");

  const models = [
    { n: "01", t: "DeepSeek (deepseek-v4-flash)", role: "核心 LLM", d: "学情诊断 · 学习计划生成 · 各类练习内容出题与评估 · 苏格拉底式辅导对话", c: BLUE, tasks: ["六维评分", "计划生成", "出题评估", "辅导对话"] },
    { n: "02", t: "智谱 GLM-4.6V (glm-4.6v-flash)", role: "视觉模型", d: "图片 OCR 识别 · 文件内容提取 · 所有图像识别功能统一入口", c: TEAL, tasks: ["图片 OCR", "文件提取", "视觉理解"] },
    { n: "03", t: "BAAI/bge-small-zh-v1.5", role: "Embedding 模型", d: "384 维向量生成 · 通过 SiliconFlow 调用 · 用于 RAG 语义检索", c: ORANGE, tasks: ["向量生成", "语义索引"] },
    { n: "04", t: "Milvus 2.3.3", role: "向量数据库", d: "存储学习材料向量 · 余弦相似度检索 · 可选启用（auto-init=false 时降级关键词检索）", c: RED, tasks: ["向量存储", "相似度检索"] },
  ];
  const cw = (CW - 0.3) / 2;
  const ch = 2.1;
  const gy = 2.25;
  models.forEach((m, i) => {
    const col = i % 2, row = Math.floor(i / 2);
    const x = M + col * (cw + 0.3);
    const y = gy + row * (ch + 0.2);
    addRect(s, { x, y, w: cw, h: ch, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
    addRect(s, { x, y, w: cw, h: 0.16, fill: m.c });
    addText(s, m.n, { x: x + 0.3, y: y + 0.42, w: 0.8, h: 0.45, fontSize: 22, color: m.c, bold: true, align: "left", margin: 0, wrap: false });
    addText(s, m.role, { x: x + cw - 2.2, y: y + 0.42, w: 1.8, h: 0.4, fontSize: 12, color: m.c, bold: true, align: "right" });
    addText(s, m.t, { x: x + 1.15, y: y + 0.42, w: cw - 3.3, h: 0.45, fontSize: 15, color: INK, bold: true, align: "left", valign: "middle" });
    addText(s, m.d, { x: x + 0.3, y: y + 0.95, w: cw - 0.6, h: 0.6, fontSize: 12.5, color: MUTED, align: "left", valign: "top" });
    // 任务标签
    let tx = x + 0.3;
    m.tasks.forEach((t, ti) => {
      const tw = t.length * 0.12 + 0.3;
      addRect(s, { x: tx, y: y + 1.58, w: tw, h: 0.35, fill: SOFT, radius: 0.04 });
      addText(s, t, { x: tx, y: y + 1.58, w: tw, h: 0.35, fontSize: 10.5, color: m.c, bold: true, align: "center", valign: "middle", margin: 0, wrap: false });
      tx += tw + 0.12;
    });
  });

  addFooter(s, 11);
}

// ============================================================
// 12 技术栈一览
// ============================================================
function slideTechStack() {
  const s = addSlide();
  addHeader(s, "TECH STACK · 技术栈一览", "前后端全栈技术选型", BLUE);

  // 后端
  const lx = M, lw = 5.5;
  addRect(s, { x: lx, y: 2.2, w: lw, h: 4.55, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: lx, y: 2.2, w: lw, h: 0.18, fill: BLUE });
  addText(s, "后端 · Backend", { x: lx + 0.35, y: 2.45, w: 4.5, h: 0.4, fontSize: 18, color: INK, bold: true, align: "left" });
  const backRows = [
    ["Spring Boot", "3.3.1", "主框架"],
    ["MyBatis", "3.0.3", "持久层 ORM"],
    ["MySQL", "8.0", "关系型数据库"],
    ["Redis", "Lettuce", "缓存与会话"],
    ["Milvus", "2.3.3", "向量数据库（可选）"],
    ["Apache POI", "5.2.5", "Word 文档解析"],
    ["PDFBox", "3.0.1", "PDF 文档解析"],
    ["JWT (jjwt)", "0.11.5", "安全认证"],
    ["Docker", "Compose 3.5", "容器化部署"],
  ];
  backRows.forEach((r, i) => {
    const y = 3.0 + i * 0.42;
    addText(s, r[0], { x: lx + 0.35, y, w: 1.8, h: 0.36, fontSize: 13.5, color: INK, bold: true, align: "left", valign: "middle" });
    addText(s, r[1], { x: lx + 2.15, y, w: 1.2, h: 0.36, fontSize: 12, color: BLUE, bold: true, align: "left", valign: "middle", margin: 0, wrap: false });
    addText(s, r[2], { x: lx + 3.4, y, w: lw - 3.7, h: 0.36, fontSize: 12, color: MUTED, align: "left", valign: "middle" });
    if (i < backRows.length - 1) addHairline(s, y + 0.38, lx + 0.35, lw - 0.7);
  });

  // 前端
  const rx = 6.8, rw = 5.63;
  addRect(s, { x: rx, y: 2.2, w: rw, h: 4.55, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: rx, y: 2.2, w: rw, h: 0.18, fill: TEAL });
  addText(s, "前端 · Frontend", { x: rx + 0.35, y: 2.45, w: 4.5, h: 0.4, fontSize: 18, color: INK, bold: true, align: "left" });
  const frontRows = [
    ["Vue 3", "latest", "响应式框架"],
    ["Vite", "8.1.5", "极速构建工具"],
    ["Pinia", "4.0.2", "状态管理"],
    ["Vue Router", "5.2.0", "SPA 路由"],
    ["Element Plus", "2.8.0", "UI 组件库"],
    ["Sass", "1.100.0", "CSS 预处理器"],
    ["Axios", "1.5.0", "HTTP 客户端"],
    ["SCSS 变量", "自定义", "Meeko 设计系统"],
    ["Web Speech API", "原生", "语音识别转写"],
  ];
  frontRows.forEach((r, i) => {
    const y = 3.0 + i * 0.42;
    addText(s, r[0], { x: rx + 0.35, y, w: 1.8, h: 0.36, fontSize: 13.5, color: INK, bold: true, align: "left", valign: "middle" });
    addText(s, r[1], { x: rx + 2.15, y, w: 1.3, h: 0.36, fontSize: 12, color: TEAL, bold: true, align: "left", valign: "middle", margin: 0, wrap: false });
    addText(s, r[2], { x: rx + 3.5, y, w: rw - 3.8, h: 0.36, fontSize: 12, color: MUTED, align: "left", valign: "middle" });
    if (i < frontRows.length - 1) addHairline(s, y + 0.38, rx + 0.35, rw - 0.7);
  });

  addFooter(s, 12);
}

// ============================================================
// 13 创新点
// ============================================================
function slideInnovation() {
  const s = addSlide();
  addHeader(s, "INNOVATION · 创新点", "四大创新，构成差异化壁垒", BLUE);

  const items = [
    { t: "AI 自动构建知识图谱", d: "非人工录入，「抽取→关系推断→题目关联」三段式 AI 流水线，自动归并同义词、推断前驱后继边", c: BLUE, tag: "知识工程" },
    { t: "苏格拉底式脚手架辅导", d: "意图识别区分「问答案」与「求辅导」，辅导模式永不直接给答案，四步引导让学生自己推导", c: ORANGE, tag: "教育理念" },
    { t: "计划完成自动反思重诊断", d: "感知—规划—行动—反思完整 Agent 闭环，聚合学习记录重算掌握度，画像自动更新", c: RED, tag: "自适应" },
    { t: "多智能体零侵入扩展", d: "策略模式 + 统一调度器，新增学习类型只需实现两个方法，系统可持续扩展", c: TEAL, tag: "架构设计" },
  ];
  const cw = (CW - 0.3) / 2;
  const ch = 2.15;
  const gy = 2.25;
  items.forEach((it, i) => {
    const col = i % 2, row = Math.floor(i / 2);
    const x = M + col * (cw + 0.3);
    const y = gy + row * (ch + 0.2);
    addRect(s, { x, y, w: cw, h: ch, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
    addRect(s, { x, y, w: cw, h: 0.16, fill: it.c });
    addChip(s, String(i + 1).padStart(2, "0"), { x: x + 0.3, y: y + 0.5, w: 0.62, h: 0.62, fontSize: 20, color: it.c });
    addText(s, it.t, { x: x + 1.05, y: y + 0.48, w: cw - 1.3, h: 0.55, fontSize: 20, color: INK, bold: true, align: "left", valign: "middle" });
    // 标签
    const tagW = it.tag.length * 0.15 + 0.4;
    addRect(s, { x: x + cw - tagW - 0.3, y: y + 0.5, w: tagW, h: 0.35, fill: SOFT, radius: 0.04 });
    addText(s, it.tag, { x: x + cw - tagW - 0.3, y: y + 0.5, w: tagW, h: 0.35, fontSize: 11, color: it.c, bold: true, align: "center", valign: "middle", margin: 0, wrap: false });
    addText(s, it.d, { x: x + 0.3, y: y + 1.25, w: cw - 0.6, h: 0.75, fontSize: 13, color: MUTED, align: "left", valign: "top" });
  });

  addFooter(s, 13);
}

// ============================================================
// 14 功能模块
// ============================================================
function slideFeatures() {
  const s = addSlide();
  addHeader(s, "FEATURES · 功能模块", "25+ 页面 · 九大功能板块", TEAL);

  const modules = [
    { t: "学情诊断", items: "对话诊断 · 试卷测试 · 文件上传 · 诊断结果", c: BLUE, n: "4 页" },
    { t: "AI 陪聊", items: "意图识别 · 多轮对话 · 苏格拉底辅导", c: ORANGE, n: "1 页" },
    { t: "学习计划", items: "计划总览 · 详情 · AI 调整", c: TEAL, n: "3 页" },
    { t: "学习中心", items: "词汇 · 听力 · 口语 · 阅读 · 语法 · 写作 · 翻译 · 报告", c: RED, n: "9 页" },
    { t: "知识图谱", items: "自研 SVG 力导向图 · 掌握度可视化", c: BLUE, n: "1 页" },
    { t: "积分系统", items: "完成任务获积分 · 连续打卡激励", c: TEAL, n: "1 页" },
    { t: "学习小组", items: "小组管理 · 协作学习", c: ORANGE, n: "1 页" },
    { t: "个人中心", items: "用户信息 · 学情档案", c: RED, n: "1 页" },
  ];
  const cw = (CW - 3 * 0.25) / 4;
  const ch = 2.0;
  const gy = 2.25;
  modules.forEach((m, i) => {
    const col = i % 4, row = Math.floor(i / 4);
    const x = M + col * (cw + 0.25);
    const y = gy + row * (ch + 0.25);
    addRect(s, { x, y, w: cw, h: ch, fill: SURFACE, line: LINE, lineW: 1, radius: 0.08 });
    addRect(s, { x, y, w: cw, h: 0.14, fill: m.c });
    addText(s, m.n, { x: x + cw - 1.0, y: y + 0.3, w: 0.8, h: 0.3, fontSize: 10, color: FAINT, bold: true, align: "right", margin: 0, wrap: false });
    addText(s, m.t, { x: x + 0.25, y: y + 0.45, w: cw - 0.5, h: 0.45, fontSize: 17, color: INK, bold: true, align: "left" });
    addText(s, m.items, { x: x + 0.25, y: y + 1.0, w: cw - 0.5, h: 0.85, fontSize: 11.5, color: MUTED, align: "left", valign: "top" });
  });

  // 底部设计说明
  addRect(s, { x: M, y: 5.55, w: CW, h: 1.0, fill: SOFT, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: M, y: 5.55, w: 0.12, h: 1.0, fill: TEAL });
  addText(s, "前端设计语言", { x: M + 0.45, y: 5.7, w: 3, h: 0.35, fontSize: 14, color: TEAL, bold: true, align: "left" });
  addText(s, "Meeko 极简设计 · 纯白背景 · 黑色文字 #1d1d1d · 1px 细线分隔 · 无阴影无渐变 · Element Plus 组件深度定制", {
    x: M + 0.45, y: 6.1, w: CW - 1.0, h: 0.35, fontSize: 13.5, color: INK, align: "left",
  });

  addFooter(s, 14);
}

// ============================================================
// 15 应用前景①: 目标用户与场景
// ============================================================
function slideProspects1() {
  const s = addSlide();
  addHeader(s, "PROSPECTS · 应用前景 ①", "目标用户与使用场景", BLUE);

  // C 端
  const cw = (CW - 0.3) / 2;
  const ch = 4.35;
  // C 端
  addRect(s, { x: M, y: 2.2, w: cw, h: ch, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: M, y: 2.2, w: cw, h: 0.18, fill: BLUE });
  addText(s, "C 端 · 个人学习者", { x: M + 0.35, y: 2.5, w: 4, h: 0.4, fontSize: 19, color: INK, bold: true, align: "left" });
  addText(s, "面向各类英语考试备考学生", { x: M + 0.35, y: 2.95, w: 4.5, h: 0.35, fontSize: 13, color: MUTED, align: "left" });

  const cUsers = [
    { t: "四六级备考", d: "CET4 / CET6 词汇 · 听力 · 阅读 · 写作全维度训练" },
    { t: "雅思托福", d: "IELTS / TOEFL 口语模拟 · AI 四维评分反馈" },
    { t: "中高考冲刺", d: "初中 / 高中英语 · 语法专项 · 阅读理解" },
    { t: "日常提升", d: "个性化路径 · 碎片化学习 · AI 陪聊练习" },
  ];
  cUsers.forEach((u, i) => {
    const y = 3.5 + i * 0.72;
    addRect(s, { x: M + 0.35, y: y + 0.08, w: 0.1, h: 0.36, fill: BLUE });
    addText(s, u.t, { x: M + 0.55, y, w: 2, h: 0.5, fontSize: 15, color: INK, bold: true, align: "left", valign: "middle" });
    addText(s, u.d, { x: M + 2.6, y, w: cw - 2.95, h: 0.5, fontSize: 12, color: MUTED, align: "left", valign: "middle" });
  });

  // B 端
  const rx = M + cw + 0.3;
  addRect(s, { x: rx, y: 2.2, w: cw, h: ch, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: rx, y: 2.2, w: cw, h: 0.18, fill: TEAL });
  addText(s, "B 端 · 教育机构与学校", { x: rx + 0.35, y: 2.5, w: 4, h: 0.4, fontSize: 19, color: INK, bold: true, align: "left" });
  addText(s, "面向教育数字化转型的机构客户", { x: rx + 0.35, y: 2.95, w: 4.5, h: 0.35, fontSize: 13, color: MUTED, align: "left" });

  const bUsers = [
    { t: "高校外语学院", d: "批量学情管理 · 知识图谱可视化 · 进度追踪" },
    { t: "教育培训机构", d: "智能组卷 · AI 批改 · 学情报告生成" },
    { t: "K12 英语教学", d: "小学 / 初中 / 高中全学段覆盖 · 差异化教学" },
    { t: "在线教育平台", d: "API 开放 · 学情诊断与路径规划能力嵌入" },
  ];
  bUsers.forEach((u, i) => {
    const y = 3.5 + i * 0.72;
    addRect(s, { x: rx + 0.35, y: y + 0.08, w: 0.1, h: 0.36, fill: TEAL });
    addText(s, u.t, { x: rx + 0.55, y, w: 2, h: 0.5, fontSize: 15, color: INK, bold: true, align: "left", valign: "middle" });
    addText(s, u.d, { x: rx + 2.6, y, w: cw - 2.95, h: 0.5, fontSize: 12, color: MUTED, align: "left", valign: "middle" });
  });

  addFooter(s, 15);
}

// ============================================================
// 16 应用前景②: 商业模式与社会价值
// ============================================================
function slideProspects2() {
  const s = addSlide();
  addHeader(s, "PROSPECTS · 应用前景 ②", "商业模式与社会价值", BLUE);

  const cols = [
    {
      t: "商业模式", c: BLUE,
      rows: [
        ["SaaS 订阅", "按学科 / 周期订阅，基础功能免费，进阶能力付费"],
        ["增值服务", "AI 诊断报告 · 智能组卷 · 口语陪练 · 写作批改"],
        ["API 开放", "封装学情诊断 / 路径规划能力，按调用量计费"],
        ["数据服务", "学情大数据分析 · 学习效果报告 · 知识图谱授权"],
      ],
    },
    {
      t: "社会价值", c: ORANGE,
      rows: [
        ["教育数字化", "响应国家教育数字化战略，推动个性化学习普惠"],
        ["弥合差距", "弥合优质教育资源分配不均，让 AI 导师人人可及"],
        ["终身学习", "支持小学到出国考试全学段，陪伴终身英语学习"],
        ["教育创新", "验证「多智能体 + 知识图谱」在教育场景的可行性"],
      ],
    },
    {
      t: "竞争优势", c: TEAL,
      rows: [
        ["完整闭环", "诊断→规划→执行→反思，非碎片化功能堆砌"],
        ["AI 原生", "非套壳产品，多模型 + 知识图谱 + RAG 深度集成"],
        ["自适应", "反思闭环让系统越用越精准，形成用户粘性壁垒"],
        ["可扩展", "多智能体架构支持持续新增学习类型"],
      ],
    },
  ];
  const cw = (CW - 2 * 0.3) / 3;
  const y = 2.2, h = 4.55;
  cols.forEach((c, i) => {
    const x = M + i * (cw + 0.3);
    addRect(s, { x, y, w: cw, h, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
    addRect(s, { x, y, w: cw, h: 0.18, fill: c.c });
    addText(s, c.t, { x: x + 0.3, y: y + 0.45, w: cw - 0.6, h: 0.45, fontSize: 19, color: INK, bold: true, align: "left" });
    let ry = y + 1.15;
    c.rows.forEach((r) => {
      addText(s, r[0], { x: x + 0.3, y: ry, w: cw - 0.6, h: 0.35, fontSize: 14, color: c.c, bold: true, align: "left" });
      ry += 0.42;
      addText(s, r[1], { x: x + 0.3, y: ry, w: cw - 0.6, h: 0.55, fontSize: 12, color: MUTED, align: "left", valign: "top" });
      ry += 0.65;
    });
  });

  addFooter(s, 16);
}

// ============================================================
// 17 总结与展望（深色）
// ============================================================
function slideClosing() {
  const s = addSlide(NAVY);

  addText(s, "让每一个学生，都拥有一位", {
    x: M, y: 1.5, w: CW, h: 0.9, fontSize: 40, color: SURFACE, bold: true, align: "center",
  });
  addText(s, [
    { text: "「懂自己」", options: { color: "60A5FA", bold: true } },
    { text: " 的 AI 导师", options: { color: SURFACE, bold: true } },
  ], { x: M, y: 2.45, w: CW, h: 0.9, fontSize: 40, align: "center" });

  // 闭环回顾
  const stages = ["学情诊断", "路径规划", "工具执行", "记忆反思"];
  const sw = 2.4, gap = 0.4, y = 3.65, sh = 0.7;
  const colors = [BLUE, TEAL, ORANGE, RED];
  stages.forEach((st, i) => {
    const x = M + (CW - (4 * sw + 3 * gap)) / 2 + i * (sw + gap);
    addRect(s, { x, y, w: sw, h: sh, fill: colors[i], radius: 0.1 });
    addText(s, st, { x, y, w: sw, h: sh, fontSize: 16, color: SURFACE, bold: true, align: "center", valign: "middle" });
    if (i < stages.length - 1) addText(s, "→", { x: x + sw, y, w: gap, h: sh, fontSize: 16, color: "CBD5E1", align: "center", valign: "middle" });
  });
  addText(s, "↺ 持续自适应闭环", { x: M, y: 4.5, w: CW, h: 0.35, fontSize: 14, color: "CBD5E1", align: "center" });

  // 未来展望
  addHairline(s, 5.1, M + 2, CW - 4, "334155");
  addText(s, "未来展望", { x: M, y: 5.25, w: CW, h: 0.35, fontSize: 15, color: "60A5FA", bold: true, align: "center", charSpacing: 2 });
  const futures = [
    "间隔重复（遗忘曲线算法）",
    "记忆注入层 · 画像 + 掌握度注入 Prompt",
    "流式对话输出（SSE）",
    "错题本 + 同类题重练",
  ];
  const fw = 2.7, fg = 0.25, fy = 5.75;
  futures.forEach((f, i) => {
    const x = M + (CW - (4 * fw + 3 * fg)) / 2 + i * (fw + fg);
    addRect(s, { x, y: fy, w: fw, h: 0.6, fill: "1E293B", line: "334155", lineW: 1, radius: 0.08 });
    addText(s, f, { x, y: fy, w: fw, h: 0.6, fontSize: 12, color: "E2E8F0", align: "center", valign: "middle" });
  });

  addText(s, "谢谢各位评委老师", {
    x: M, y: 6.65, w: CW, h: 0.5, fontSize: 20, color: SURFACE, bold: true, align: "center",
  });
}

// ============================================================
// 生成
// ============================================================
slideCover();
slideOverview();
slideBackground();
slideInfo();
slideLoop();
slideMultiAgent();
slideDiagnosis();
slideKnowledgeGraph();
slideRAG();
slideReflect();
slideModelGateway();
slideTechStack();
slideInnovation();
slideFeatures();
slideProspects1();
slideProspects2();
slideClosing();

const OUT = "包你学会智能学伴-项目介绍.pptx";
await pptx.writeFile({ fileName: OUT });
console.log(`已生成：${OUT}（共 ${TOTAL} 页）`);
