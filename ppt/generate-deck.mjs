import PptxGenJS from "pptxgenjs";

// ============================================================
// 「包你学会智能学伴」答辩演示 PPT —— 视觉强化版
// 视觉系统：深色封面/结尾 + 高饱和能力色块 + 大字号
// 设计张力：技术严谨 与 视觉冲击 的平衡
// ============================================================

const pptx = new PptxGenJS();
pptx.defineLayout({ name: "WIDE", width: 13.333, height: 7.5 });
pptx.layout = "WIDE";

// ---- 设计令牌 ----
const FONT = "Microsoft YaHei";
const INK = "0F172A";     // 深墨蓝（主文字）
const MUTED = "475569";   // 次级文字
const FAINT = "94A3B8";   // 弱化文字
const LINE = "E2E8F0";    // 细线
const SURFACE = "FFFFFF"; // 卡片面
const SOFT = "F1F5F9";    // 浅底
const NAVY = "0F172A";    // 深色背景（封面/结尾）

// 四大核心能力着色（增强饱和）
const BLUE = "2563EB";
const TEAL = "0D9488";
const ORANGE = "F97316";
const RED = "E11D48";

// ---- 页面几何 ----
const PW = 13.333;
const PH = 7.5;
const M = 0.9;
const CW = PW - M * 2;

const TOTAL = 12;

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

// 页脚
function addFooter(s, page, dark = false) {
  const c = dark ? "94A3B8" : FAINT;
  addHairline(s, 7.02, M, CW, dark ? "334155" : LINE);
  addText(s, "包你学会智能学伴 · StudyAgent", {
    x: M, y: 7.08, w: 5.5, h: 0.3, fontSize: 11, color: c, align: "left",
  });
  addText(s, `${String(page).padStart(2, "0")} / ${TOTAL}`, {
    x: PW - M - 1.6, y: 7.08, w: 1.6, h: 0.3, fontSize: 11, color: c, align: "right",
  });
}

// 页眉（实心色块眉标 + 大标题）
function addHeader(s, eyebrow, title, accent = BLUE, sub = null) {
  addRect(s, { x: M, y: 0.55, w: 0.34, h: 0.34, fill: accent, radius: 0.06 });
  addText(s, eyebrow, {
    x: M + 0.5, y: 0.52, w: CW - 0.5, h: 0.4, fontSize: 14, color: accent,
    bold: true, align: "left", charSpacing: 2,
  });
  addText(s, title, {
    x: M, y: 1.0, w: CW, h: 0.95, fontSize: 40, color: INK, bold: true, align: "left",
  });
  if (sub) {
    addText(s, sub, {
      x: M, y: 1.88, w: CW, h: 0.42, fontSize: 16, color: MUTED, align: "left",
    });
  }
}

// 单行 token（页码/序号）
function addChip(s, text, { x, y, w = 0.6, h = 0.6, fontSize = 22, color = INK, fill = SOFT, bold = true, align = "center" } = {}) {
  addRect(s, { x, y, w, h, fill, radius: 0.08 });
  addText(s, text, { x, y, w, h, fontSize, color, bold, align, valign: "middle", margin: 0, wrap: false });
}

// 箭头
function addArrow(s, direction, { x, y, w, h, color = "CBD5E1" }) {
  const t = { right: pptx.ShapeType.rightArrow, down: pptx.ShapeType.downArrow, left: pptx.ShapeType.leftArrow }[direction];
  s.addShape(t, { x, y, w, h, fill: { color }, line: { type: "none" } });
}

// ============================================================
// 01 封面（深色）
// ============================================================
function slideCover() {
  const s = addSlide(NAVY);

  // 左上眉标
  addRect(s, { x: M, y: 1.15, w: 0.4, h: 0.18, fill: BLUE });
  addText(s, "2026 全球校园人工智能算法精英大赛 · 算法创新赛 ·「AI+软件创新」", {
    x: M + 0.56, y: 1.0, w: 10.5, h: 0.45, fontSize: 15, color: "E2E8F0", bold: true, align: "left", charSpacing: 1,
  });

  // 主标题（超大）
  addText(s, "包你学会智能学伴", {
    x: M, y: 1.85, w: CW, h: 1.5, fontSize: 76, color: SURFACE, bold: true, align: "left", charSpacing: 2,
  });
  addText(s, "StudyAgent", {
    x: M + 0.05, y: 3.35, w: 6, h: 0.6, fontSize: 24, color: "94A3B8", bold: true, align: "left", charSpacing: 5,
  });

  // 分隔线 + 副标题
  addHairline(s, 4.15, M + 0.05, 8.0, "334155");
  addText(s, "基于大模型 Agent 的自适应英语学习伴学智能体", {
    x: M, y: 4.4, w: CW, h: 0.55, fontSize: 26, color: SURFACE, align: "left",
  });
  addText(s, "从「千人一面」到「一人一策」的英语 AI 私教", {
    x: M, y: 5.05, w: CW, h: 0.45, fontSize: 17, color: "E2E8F0", align: "left",
  });

  // 四大能力色标（大色块）
  const swatches = [BLUE, TEAL, ORANGE, RED];
  const labels = ["学情诊断", "路径规划", "实时干预", "记忆反思"];
  const sw = 2.7, gap = 0.3, y0 = 5.85;
  swatches.forEach((c, i) => {
    const x = M + i * (sw + gap);
    addRect(s, { x, y: y0, w: sw, h: 0.5, fill: c, radius: 0.08 });
    addText(s, labels[i], { x, y: y0, w: sw, h: 0.5, fontSize: 15, color: SURFACE, bold: true, align: "center", valign: "middle" });
  });

  // 底部元信息
  addText(s, "参赛团队 · 包你满意队", { x: M, y: 6.75, w: 6, h: 0.36, fontSize: 14, color: "E2E8F0", align: "left" });
  addText(s, "2026.09", { x: PW - M - 3, y: 6.75, w: 3, h: 0.36, fontSize: 14, color: "94A3B8", align: "right" });
}

// ============================================================
// 02 答辩主线
// ============================================================
function slideAgenda() {
  const s = addSlide();
  addHeader(s, "OVERVIEW · 答辩主线", "一条逻辑链，讲透一个完整智能体", BLUE);

  const steps = [
    { t: "痛点", d: "为什么做" },
    { t: "方案闭环", d: "怎么做" },
    { t: "四大能力", d: "演示 4 个镜头" },
    { t: "技术架构", d: "不是套壳" },
    { t: "创新 / 商业", d: "价值与落地" },
    { t: "总结", d: "收尾" },
  ];
  const sw = 1.78, gap = 0.18, y = 2.3;
  steps.forEach((st, i) => {
    const x = M + i * (sw + gap);
    addRect(s, { x, y, w: sw, h: 1.2, fill: i === 0 ? NAVY : SURFACE, line: LINE, lineW: 1, radius: 0.08 });
    addText(s, String(i + 1).padStart(2, "0"), {
      x: x + 0.16, y: y + 0.14, w: 0.7, h: 0.42, fontSize: 22, color: i === 0 ? SURFACE : BLUE, bold: true, align: "left",
    });
    addText(s, st.t, { x: x + 0.16, y: y + 0.56, w: sw - 0.32, h: 0.36, fontSize: 17, color: i === 0 ? SURFACE : INK, bold: true, align: "left" });
    addText(s, st.d, { x: x + 0.16, y: y + 0.9, w: sw - 0.32, h: 0.26, fontSize: 11, color: i === 0 ? "CBD5E1" : FAINT, align: "left" });
    if (i < steps.length - 1) addText(s, "→", { x: x + sw, y: y + 0.35, w: gap, h: 0.45, fontSize: 16, color: FAINT, align: "center" });
  });

  // 关键信息框
  addRect(s, { x: M, y: 4.1, w: CW, h: 1.95, fill: SOFT, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: M, y: 4.1, w: 0.12, h: 1.95, fill: BLUE });
  addText(s, "贯穿全程的一句话", { x: M + 0.5, y: 4.4, w: 7, h: 0.36, fontSize: 14, color: BLUE, bold: true, align: "left", charSpacing: 1 });
  addText(s, "这不是一个能聊天的 GPT 套壳，而是一个具备", {
    x: M + 0.5, y: 4.9, w: CW - 1.0, h: 0.5, fontSize: 22, color: INK, align: "left",
  });
  addText(s, [
    { text: "「规划 · 记忆 · 工具使用 · 反思」", options: { color: BLUE, bold: true } },
    { text: " 四件套的完整智能体。", options: { color: INK } },
  ], {
    x: M + 0.5, y: 5.45, w: CW - 1.0, h: 0.5, fontSize: 22, color: INK, align: "left",
  });

  addFooter(s, 2);
}

// ============================================================
// 03 痛点
// ============================================================
function slidePain() {
  const s = addSlide();
  addHeader(s, "WHY · 痛点与机会", "传统英语学习，为什么「千人一面」？", BLUE);

  const pains = [
    { k: "功能分散", d: "背单词、听力、口语分散在不同 App，数据互不相通" },
    { k: "缺乏个性化", d: "计划千篇一律，不因个体水平差异而调整" },
    { k: "无持续跟踪", d: "学情无沉淀，缺乏对学生的长期记忆" },
    { k: "反馈滞后", d: "做完题只看对错，不知「为什么错、怎么改」" },
  ];
  const cw = (CW - 3 * 0.3) / 4;
  const y = 2.35, h = 2.9;
  pains.forEach((p, i) => {
    const x = M + i * (cw + 0.3);
    addRect(s, { x, y, w: cw, h, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
    addRect(s, { x, y, w: cw, h: 0.16, fill: BLUE });
    addChip(s, String(i + 1).padStart(2, "0"), { x: x + 0.22, y: y + 0.42, w: 0.66, h: 0.66, fontSize: 22, color: BLUE });
    addText(s, p.k, { x: x + 0.22, y: y + 1.3, w: cw - 0.44, h: 0.5, fontSize: 22, color: INK, bold: true, align: "left" });
    addText(s, p.d, { x: x + 0.22, y: y + 1.92, w: cw - 0.44, h: 0.9, fontSize: 13.5, color: MUTED, align: "left", valign: "top" });
  });

  // 结论
  addRect(s, { x: M, y: 5.6, w: CW, h: 1.1, fill: NAVY, radius: 0.1 });
  addText(s, "大模型 Agent 的出现，让我们第一次有能力做一个", {
    x: M + 0.5, y: 5.75, w: CW - 1.0, h: 0.42, fontSize: 19, color: SURFACE, align: "left",
  });
  addText(s, [
    { text: "「既懂知识、又懂学生」", options: { color: "60A5FA", bold: true } },
    { text: " 的英语学伴。", options: { color: SURFACE } },
  ], { x: M + 0.5, y: 6.2, w: CW - 1.0, h: 0.42, fontSize: 19, color: SURFACE, align: "left" });

  addFooter(s, 3);
}

// ============================================================
// 04 闭环总览
// ============================================================
function slideLoop() {
  const s = addSlide();
  addHeader(s, "HOW · 产品闭环", "一条持续自我优化的闭环，而非功能堆砌", BLUE);

  const stages = [
    { en: "感知 · Perception", cn: "学情诊断", d: "构建六维画像", c: BLUE },
    { en: "规划 · Planning", cn: "路径规划", d: "生成个性化计划", c: TEAL },
    { en: "行动 · Action", cn: "工具执行", d: "七类练习工具", c: ORANGE },
    { en: "反思 · Reflection", cn: "记忆反思", d: "重诊断再规划", c: RED },
  ];
  const bw = 2.55, gap = 0.32, y = 2.45, bh = 2.75;
  stages.forEach((st, i) => {
    const x = M + i * (bw + gap);
    addRect(s, { x, y, w: bw, h: bh, fill: SURFACE, line: st.c, lineW: 2, radius: 0.1 });
    addRect(s, { x, y, w: bw, h: 0.18, fill: st.c });
    addText(s, st.en, { x: x + 0.26, y: y + 0.45, w: bw - 0.52, h: 0.4, fontSize: 13, color: st.c, bold: true, align: "left", charSpacing: 1 });
    addText(s, st.cn, { x: x + 0.26, y: y + 0.95, w: bw - 0.52, h: 0.7, fontSize: 32, color: INK, bold: true, align: "left" });
    addText(s, st.d, { x: x + 0.26, y: y + 1.78, w: bw - 0.52, h: 0.4, fontSize: 15, color: MUTED, align: "left" });
    addText(s, String(i + 1).padStart(2, "0"), { x: x + bw - 0.9, y: y + 2.25, w: 0.7, h: 0.46, fontSize: 24, color: st.c, bold: true, align: "right" });
    if (i < stages.length - 1) addArrow(s, "right", { x: x + bw + 0.02, y: y + bh / 2 - 0.22, w: 0.3, h: 0.44, color: "CBD5E1" });
  });

  // 回环
  addText(s, "↺ 计划全部完成 → 自动反思重诊断 → 回到第一步", {
    x: M, y: 5.55, w: CW, h: 0.45, fontSize: 17, color: RED, bold: true, align: "center",
  });
  addText(s, "薄弱项不断补强 · 已掌握的自动减负 · 系统「越用越懂你」", {
    x: M, y: 6.15, w: CW, h: 0.4, fontSize: 14, color: MUTED, align: "center",
  });

  addFooter(s, 4);
}

// ============================================================
// 05 核心能力① 学情诊断
// ============================================================
function slideDiagnosis() {
  const s = addSlide();
  addHeader(s, "核心能力 01", "学情诊断 · 像老师一样主动发问", BLUE);

  addRect(s, { x: M, y: 2.15, w: 5.3, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addText(s, "三种诊断方式", { x: M + 0.34, y: 2.45, w: 4.6, h: 0.4, fontSize: 18, color: BLUE, bold: true, align: "left" });
  const modes = [
    { n: "1", t: "引导式对话诊断", d: "状态机多轮发问：目标考试 · 目标分数 · 薄弱项" },
    { n: "2", t: "测试诊断", d: "自动组卷测评，得分实时写入画像" },
    { n: "3", t: "文件 / 图片诊断", d: "GLM-4.6V OCR 识别 + DeepSeek 六维评分" },
  ];
  modes.forEach((m, i) => {
    const y = 3.1 + i * 1.22;
    addChip(s, m.n, { x: M + 0.34, y, w: 0.56, h: 0.56, fontSize: 18, color: BLUE });
    addText(s, m.t, { x: M + 1.08, y: y - 0.05, w: 4.0, h: 0.4, fontSize: 17, color: INK, bold: true, align: "left" });
    addText(s, m.d, { x: M + 1.08, y: y + 0.38, w: 3.95, h: 0.6, fontSize: 12.5, color: MUTED, align: "left", valign: "top" });
  });

  // 右：六维画像
  const rx = 6.55, rw = 5.88;
  addRect(s, { x: rx, y: 2.15, w: rw, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addText(s, "六维能力画像", { x: rx + 0.34, y: 2.45, w: 3.5, h: 0.4, fontSize: 18, color: BLUE, bold: true, align: "left" });
  addText(s, "听力 40 分 · 明显薄弱项", { x: rx + 2.9, y: 2.45, w: 2.7, h: 0.4, fontSize: 13, color: RED, bold: true, align: "right" });

  const dims = [
    { label: "词汇", score: 78, weak: false },
    { label: "语法", score: 64, weak: false },
    { label: "阅读", score: 71, weak: false },
    { label: "听力", score: 40, weak: true },
    { label: "写作", score: 58, weak: false },
    { label: "口语", score: 52, weak: false },
  ];
  const ly = 3.0, lrow = 0.68, lg = 0.1;
  dims.forEach((d, i) => {
    const y = ly + i * (lrow + lg);
    const color = d.weak ? RED : BLUE;
    addText(s, d.label, { x: rx + 0.34, y, w: 1.1, h: lrow - 0.1, fontSize: 15, color: d.weak ? RED : INK, bold: d.weak, align: "left", valign: "middle" });
    addRect(s, { x: rx + 1.5, y: y + (lrow - 0.1) / 2 - 0.1, w: 3.4, h: 0.2, fill: SOFT });
    addRect(s, { x: rx + 1.5, y: y + (lrow - 0.1) / 2 - 0.1, w: 3.4 * d.score / 100, h: 0.2, fill: color });
    addText(s, `${d.score}`, { x: rx + 1.5 + 3.4 + 0.05, y, w: 0.75, h: lrow - 0.1, fontSize: 15, color: color, bold: true, align: "right", valign: "middle" });
    if (d.weak) addText(s, "薄弱", { x: rx + 1.5, y: y + (lrow - 0.1) / 2 + 0.14, w: 0.8, h: 0.26, fontSize: 10, color: RED, bold: true, align: "left" });
  });

  addFooter(s, 5);
}

// ============================================================
// 06 核心能力② 路径规划
// ============================================================
function slidePlanning() {
  const s = addSlide();
  addHeader(s, "核心能力 02", "路径规划 · 一人一策的学习计划", TEAL);

  const cols = [
    { t: "AI 生成学习计划", d: "六维分数 + 薄弱/优势项喂给大模型，产出结构化每日任务", sub: "长期目标 → 周里程碑 → 每日任务" },
    { t: "薄弱项自动加码", d: "听力弱 → 计划中听力训练被重点安排", sub: "「千人千面」，而非均匀分配" },
    { t: "知识图谱路径推荐", d: "AI 自动建图谱，BFS 算法生成「先易后难」补弱路径", sub: "前置知识点先于后继知识点" },
  ];
  const cw = (CW - 2 * 0.3) / 3;
  const y = 2.3, h = 3.7;
  cols.forEach((c, i) => {
    const x = M + i * (cw + 0.3);
    addRect(s, { x, y, w: cw, h, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
    addRect(s, { x, y, w: cw, h: 0.18, fill: TEAL });
    addChip(s, String(i + 1).padStart(2, "0"), { x: x + 0.26, y: y + 0.5, w: 0.6, h: 0.6, fontSize: 20, color: TEAL });
    addText(s, c.t, { x: x + 0.26, y: y + 1.32, w: cw - 0.52, h: 0.5, fontSize: 20, color: INK, bold: true, align: "left" });
    addText(s, c.d, { x: x + 0.26, y: y + 1.92, w: cw - 0.52, h: 1.05, fontSize: 13, color: MUTED, align: "left", valign: "top" });
    addHairline(s, y + 3.05, x + 0.26, cw - 0.52);
    addText(s, c.sub, { x: x + 0.26, y: y + 3.18, w: cw - 0.52, h: 0.45, fontSize: 12.5, color: TEAL, bold: true, align: "left" });
  });

  addText(s, "支持 AI 调整 / 手动调整；计划全部完成后自动反思重诊断，生成下一轮计划", {
    x: M, y: 6.25, w: CW, h: 0.4, fontSize: 14, color: MUTED, align: "center",
  });

  addFooter(s, 6);
}

// ============================================================
// 07 核心能力③ 实时干预
// ============================================================
function slideIntervene() {
  const s = addSlide();
  addHeader(s, "核心能力 03", "实时干预 · 苏格拉底式脚手架辅导", ORANGE);

  addRect(s, { x: M, y: 2.15, w: 4.4, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: M, y: 2.15, w: 0.12, h: 4.6, fill: ORANGE });
  addText(s, "意图识别", { x: M + 0.4, y: 2.45, w: 3.6, h: 0.4, fontSize: 18, color: ORANGE, bold: true, align: "left" });
  const intents = [
    { t: "question", d: "「问答案」→ 直接答疑", c: FAINT },
    { t: "tutor", d: "「求辅导」→ 四步引导", c: ORANGE },
  ];
  intents.forEach((it, i) => {
    const y = 3.05 + i * 1.05;
    addRect(s, { x: M + 0.4, y, w: 1.7, h: 0.5, fill: i === 1 ? ORANGE : SOFT, radius: 0.06 });
    addText(s, it.t, { x: M + 0.4, y, w: 1.7, h: 0.5, fontSize: 13, color: i === 1 ? SURFACE : MUTED, bold: true, align: "center", valign: "middle", margin: 0, wrap: false });
    addText(s, it.d, { x: M + 0.4, y: y + 0.52, w: 3.6, h: 0.4, fontSize: 13, color: MUTED, align: "left" });
  });
  addText(s, "四步引导法", { x: M + 0.4, y: 4.5, w: 3.6, h: 0.34, fontSize: 15, color: INK, bold: true, align: "left" });
  addText(s, "确认理解 → 拆解问题 → 提示引导 → 验证总结", {
    x: M + 0.4, y: 4.9, w: 3.75, h: 0.9, fontSize: 13, color: MUTED, align: "left", valign: "top",
  });
  addText(s, "Prompt 约束：永远不直接给答案", {
    x: M + 0.4, y: 5.9, w: 3.7, h: 0.5, fontSize: 15, color: RED, bold: true, align: "left",
  });

  // 右侧对话
  const cx = 5.7, cw = 6.73;
  addRect(s, { x: cx, y: 2.15, w: cw, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addText(s, "真实对话 · 原样录屏", { x: cx + 0.32, y: 2.45, w: 4.5, h: 0.4, fontSize: 16, color: INK, bold: true, align: "left" });
  const chat = [
    { who: "student", t: "这道虚拟语气的题我不会做，直接告诉我答案吧。" },
    { who: "ai", t: "没关系，我们一起来分析。suggest 后的 that 从句，谓语通常有哪两种形式？" },
    { who: "student", t: "应该是 should + 动词原形？" },
    { who: "ai", t: "很好！思路对了。那如果 should 被省略，动词要用什么形式？" },
    { who: "student", t: "动词原形……那选 A？" },
    { who: "ai", t: "非常棒，你自己推导出来了！(should)+ 动词原形。" },
  ];
  chat.forEach((c, i) => {
    const y = 2.95 + i * 0.62;
    const isAI = c.who === "ai";
    const bw = cw - 1.0;
    addRect(s, {
      x: isAI ? cx + 0.4 : cx + 0.7,
      y, w: bw, h: 0.52, fill: isAI ? SOFT : "EAEFFB", line: isAI ? LINE : "C9DBF8", lineW: 0.75, radius: 0.06,
    });
    addText(s, isAI ? "AI" : "学生", {
      x: (isAI ? cx + 0.4 : cx + 0.7) + 0.15, y, w: 0.8, h: 0.52, fontSize: 11, color: isAI ? ORANGE : BLUE, bold: true, align: "left", valign: "middle",
    });
    addText(s, c.t, {
      x: (isAI ? cx + 0.4 : cx + 0.7) + 1.0, y, w: bw - 1.15, h: 0.52, fontSize: 12, color: INK, align: "left", valign: "middle",
    });
  });

  addFooter(s, 7);
}

// ============================================================
// 08 核心能力④ 记忆与反思
// ============================================================
function slideReflect() {
  const s = addSlide();
  addHeader(s, "核心能力 04", "记忆与反思 · 越用越懂你的自适应闭环", RED);

  addRect(s, { x: M, y: 2.15, w: 5.45, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addRect(s, { x: M, y: 2.15, w: 0.12, h: 4.6, fill: RED });
  addText(s, "长期记忆", { x: M + 0.4, y: 2.45, w: 4.5, h: 0.4, fontSize: 18, color: RED, bold: true, align: "left" });
  const mem = [
    { t: "对话记忆", d: "chat_history · Redis 缓存 + MySQL 落库" },
    { t: "学情画像", d: "student_profile · 六维分数快照" },
    { t: "学习记录", d: "learning_record · 每次练习结果" },
    { t: "知识点掌握度", d: "student_knowledge_mastery" },
  ];
  mem.forEach((m, i) => {
    const y = 3.05 + i * 0.92;
    addChip(s, String(i + 1), { x: M + 0.4, y: y + 0.02, w: 0.46, h: 0.46, fontSize: 15, color: RED });
    addText(s, m.t, { x: M + 1.0, y: y - 0.02, w: 4.1, h: 0.38, fontSize: 16, color: INK, bold: true, align: "left" });
    addText(s, m.d, { x: M + 1.0, y: y + 0.36, w: 4.2, h: 0.4, fontSize: 11.5, color: MUTED, align: "left" });
  });

  // 右：反思闭环
  const rx = 6.65, rw = 5.78;
  addRect(s, { x: rx, y: 2.15, w: rw, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  addText(s, "反思闭环", { x: rx + 0.4, y: 2.45, w: 4.5, h: 0.4, fontSize: 18, color: RED, bold: true, align: "left" });
  const steps = [
    "计划全部任务完成",
    "自动聚合最近 30 条学习记录",
    "重算知识点掌握度",
    "更新画像（来源 REFLECTION）",
    "生成下一轮更精准的计划",
  ];
  steps.forEach((st, i) => {
    const y = 3.05 + i * 0.84;
    addChip(s, String(i + 1).padStart(2, "0"), { x: rx + 0.4, y, w: 0.52, h: 0.52, fontSize: 17, color: RED });
    addText(s, st, { x: rx + 1.12, y: y - 0.02, w: rw - 1.5, h: 0.56, fontSize: 15, color: INK, align: "left", valign: "middle" });
    if (i < steps.length - 1) addText(s, "↓", { x: rx + 0.52, y: y + 0.52, w: 0.3, h: 0.34, fontSize: 13, color: FAINT, align: "center" });
  });

  addFooter(s, 8);
}

// ============================================================
// 09 技术架构
// ============================================================
function slideArch() {
  const s = addSlide();
  addHeader(s, "TECH · 技术架构", "不是套壳 · 一个完整智能体", BLUE);

  addRect(s, { x: M, y: 2.15, w: 6.4, h: 4.6, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
  const stackW = 5.6, stackX = M + 0.4;
  const layers = [
    { t: "大模型网关 · DeepSeek / GLM-4.6V / BGE", h: 0.66, c: INK, sub: "多模型统一入口 · 容错降级" },
    { t: "意图识别·规划", h: 0.76, c: BLUE, sub: "Planning" },
    { t: "RAG 检索", h: 0.76, c: TEAL, sub: "Tool Use" },
    { t: "反思·记忆", h: 0.76, c: RED, sub: "Reflection" },
    { t: "FunctionDispatcher · 6 大工具统一调度", h: 0.74, c: ORANGE, sub: "词汇/听力/口语/阅读/语法/写作/翻译" },
  ];
  let y = 2.45;
  layers.forEach((l, i) => {
    addRect(s, { x: stackX, y, w: stackW, h: l.h, fill: i === 0 ? SOFT : SURFACE, line: i === 0 ? LINE : l.c, lineW: i === 0 ? 1 : 1.5, radius: 0.06 });
    addRect(s, { x: stackX, y, w: 0.12, h: l.h, fill: i === 0 ? MUTED : l.c });
    addText(s, l.t, { x: stackX + 0.32, y: y + (l.sub ? 0.05 : 0), w: stackW - 0.58, h: l.h - (l.sub ? 0.3 : 0), fontSize: i === 0 ? 13 : 15, color: INK, bold: true, align: "left", valign: "middle" });
    if (l.sub) addText(s, l.sub, { x: stackX + 0.32, y: y + l.h - 0.46, w: stackW - 0.58, h: 0.32, fontSize: 10.5, color: MUTED, align: "left" });
    y += l.h + 0.14;
  });

  // 右侧三层核心设计
  const rx = 6.7, rw = 5.73;
  addText(s, "三层核心设计", { x: rx, y: 2.25, w: 4.5, h: 0.4, fontSize: 18, color: BLUE, bold: true, align: "left" });
  const designs = [
    { n: "1", t: "智能体调度器", d: "词汇/听力/口语/阅读/语法五大工具，统一注册·统一调度", c: BLUE },
    { n: "2", t: "多模型网关", d: "DeepSeek 诊断出题 · GLM-4V 图像识别 · Embedding 向量化", c: TEAL },
    { n: "3", t: "RAG 检索增强", d: "先检索知识库再生成，关键词+向量双路召回", c: ORANGE },
  ];
  designs.forEach((d, i) => {
    const y = 2.75 + i * 1.32;
    addRect(s, { x: rx, y, w: rw, h: 1.2, fill: SURFACE, line: LINE, lineW: 1, radius: 0.08 });
    addRect(s, { x: rx, y, w: 0.1, h: 1.2, fill: d.c });
    addChip(s, d.n, { x: rx + 0.32, y: y + 0.3, w: 0.56, h: 0.56, fontSize: 18, color: d.c });
    addText(s, d.t, { x: rx + 1.02, y: y + 0.22, w: 4.4, h: 0.4, fontSize: 18, color: INK, bold: true, align: "left" });
    addText(s, d.d, { x: rx + 1.02, y: y + 0.68, w: rw - 1.3, h: 0.5, fontSize: 12, color: MUTED, align: "left", valign: "top" });
  });

  addFooter(s, 9);
}

// ============================================================
// 10 创新点
// ============================================================
function slideInnovation() {
  const s = addSlide();
  addHeader(s, "INNOVATION · 创新与体验", "四个创新点，构成差异化壁垒", BLUE);

  const items = [
    { t: "AI 自动构建知识图谱", d: "非人工录入，「抽取 → 关系推断 → 题目关联」三段式 AI 流水线", c: BLUE },
    { t: "苏格拉底式脚手架辅导", d: "不给答案、只给引导，让学生自己推导出答案", c: ORANGE },
    { t: "计划完成自动反思重诊断", d: "形成「感知—规划—行动—反思」完整 Agent 闭环", c: RED },
    { t: "知识图谱掌握度可视化", d: "节点颜色随掌握度变化，薄弱点放大描边", c: TEAL },
  ];
  const cw = (CW - 0.3) / 2;
  const ch = 2.05;
  const gy = 2.3;
  items.forEach((it, i) => {
    const col = i % 2, row = Math.floor(i / 2);
    const x = M + col * (cw + 0.3);
    const y = gy + row * (ch + 0.3);
    addRect(s, { x, y, w: cw, h: ch, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
    addRect(s, { x, y, w: cw, h: 0.16, fill: it.c });
    addChip(s, String(i + 1).padStart(2, "0"), { x: x + 0.3, y: y + 0.5, w: 0.62, h: 0.62, fontSize: 20, color: it.c });
    addText(s, it.t, { x: x + 0.3, y: y + 1.22, w: cw - 0.6, h: 0.48, fontSize: 21, color: INK, bold: true, align: "left" });
    addText(s, it.d, { x: x + 0.3, y: y + 1.72, w: cw - 0.6, h: 0.4, fontSize: 13, color: MUTED, align: "left", valign: "top" });
  });

  addFooter(s, 10);
}

// ============================================================
// 11 商业价值
// ============================================================
function slideBusiness() {
  const s = addSlide();
  addHeader(s, "BUSINESS · 商业价值", "从产品走向生态", BLUE);

  const cols = [
    { t: "目标用户", c: BLUE, rows: [["C 端", "备考四六级 / 雅思托福的学生"], ["B 端", "教育机构 · 高校外语学院"]] },
    { t: "商业模式", c: TEAL, rows: [["SaaS 订阅", "按学科 / 周期订阅，基础免费进阶付费"], ["增值服务", "AI 诊断报告 · 智能组卷 · 口语陪练"], ["API 开放", "封装学情诊断 / 路径规划能力"]] },
    { t: "社会价值", c: ORANGE, rows: [["教育数字化", "响应国家战略，推动个性化学习普惠"], ["弥合差距", "弥合优质教育资源分配不均"]] },
  ];
  const cw = (CW - 2 * 0.3) / 3;
  const y = 2.25, h = 4.45;
  cols.forEach((c, i) => {
    const x = M + i * (cw + 0.3);
    addRect(s, { x, y, w: cw, h, fill: SURFACE, line: LINE, lineW: 1, radius: 0.1 });
    addRect(s, { x, y, w: cw, h: 0.2, fill: c.c });
    addText(s, c.t, { x: x + 0.3, y: y + 0.5, w: cw - 0.6, h: 0.46, fontSize: 20, color: INK, bold: true, align: "left" });
    let ry = y + 1.2;
    c.rows.forEach((r) => {
      addText(s, r[0], { x: x + 0.3, y: ry, w: cw - 0.6, h: 0.4, fontSize: 15, color: c.c, bold: true, align: "left" });
      ry += 0.46;
      addText(s, r[1], { x: x + 0.3, y: ry, w: cw - 0.6, h: 0.75, fontSize: 12, color: MUTED, align: "left", valign: "top" });
      ry += 0.85;
    });
  });

  addFooter(s, 11);
}

// ============================================================
// 12 总结（深色）
// ============================================================
function slideClosing() {
  const s = addSlide(NAVY);

  addText(s, "让每一个学生，都拥有一位", {
    x: M, y: 2.15, w: CW, h: 1.0, fontSize: 44, color: SURFACE, bold: true, align: "center",
  });
  addText(s, [
    { text: "「懂自己」", options: { color: "60A5FA", bold: true } },
    { text: " 的 AI 导师", options: { color: SURFACE, bold: true } },
  ], { x: M, y: 3.2, w: CW, h: 1.0, fontSize: 44, align: "center" });

  // 闭环回顾
  const stages = ["学情诊断", "路径规划", "工具执行", "记忆反思"];
  const sw = 2.4, gap = 0.4, y = 4.6, sh = 0.85;
  const colors = [BLUE, TEAL, ORANGE, RED];
  stages.forEach((st, i) => {
    const x = M + (CW - (4 * sw + 3 * gap)) / 2 + i * (sw + gap);
    addRect(s, { x, y, w: sw, h: sh, fill: colors[i], radius: 0.1 });
    addText(s, st, { x, y, w: sw, h: sh, fontSize: 17, color: SURFACE, bold: true, align: "center", valign: "middle" });
    if (i < stages.length - 1) addText(s, "→", { x: x + sw, y, w: gap, h: sh, fontSize: 16, color: "CBD5E1", align: "center", valign: "middle" });
  });
  addText(s, "↺ 持续自适应闭环", { x: M, y: 5.6, w: CW, h: 0.4, fontSize: 15, color: "CBD5E1", align: "center" });

  addText(s, "谢谢各位评委老师", {
    x: M, y: 6.1, w: CW, h: 0.7, fontSize: 22, color: SURFACE, bold: true, align: "center",
  });
}

// ============================================================
// 生成
// ============================================================
slideCover();
slideAgenda();
slidePain();
slideLoop();
slideDiagnosis();
slidePlanning();
slideIntervene();
slideReflect();
slideArch();
slideInnovation();
slideBusiness();
slideClosing();

const OUT = "包你学会智能学伴-答辩演示.pptx";
await pptx.writeFile({ fileName: OUT });
console.log(`已生成：${OUT}（共 ${TOTAL} 页）`);