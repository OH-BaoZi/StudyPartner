import { profileAbilities, profileTags } from './abilityProfile'
import type { StudentProfile } from '@/types/learning'
import type {
  AbilityEvidence,
  AbilityKnowledgeBranch,
  AbilityKnowledgePoint,
  AbilityLearningRecord,
  AbilityScoreKey,
  KnowledgeState
} from '@/types/ability'

interface PointDefinition {
  id: string
  label: string
  description: string
  keywords: readonly string[]
}

// 教学知识点目录不代表个人评估；只有画像标签或本类练习的明确反馈才改变状态。
const POINTS: Record<AbilityScoreKey, readonly PointDefinition[]> = {
  vocabularyScore: [
    {
      id: 'breadth',
      label: '词汇量',
      description: '常用词、备考词汇的积累与记忆。',
      keywords: ['词汇量', '词汇积累', '单词记忆', '词汇储备']
    },
    {
      id: 'meaning',
      label: '词义理解',
      description: '结合语境理解词义、一词多义与近义区别。',
      keywords: ['词义', '一词多义', '近义', '语境猜词']
    },
    {
      id: 'collocation',
      label: '固定搭配',
      description: '辨认和使用词组、短语与固定搭配。',
      keywords: ['搭配', '短语', '词组']
    },
    {
      id: 'usage',
      label: '词汇运用',
      description: '按语境选择准确、自然的词语。',
      keywords: ['词汇运用', '用词', '选词', '词语运用']
    }
  ],
  grammarScore: [
    {
      id: 'tense',
      label: '时态与语态',
      description: '根据时间和表达意图选择时态、主动或被动语态。',
      keywords: ['时态', '语态', '现在完成', '过去完成']
    },
    {
      id: 'clause',
      label: '从句结构',
      description: '理解定语、名词性和状语从句的结构与连接方式。',
      keywords: ['从句', '关系词', '连接代词']
    },
    {
      id: 'agreement',
      label: '句法一致',
      description: '主谓一致、单复数与代词指代的一致性。',
      keywords: ['主谓一致', '单复数', '句法一致', '代词指代']
    },
    {
      id: 'verb',
      label: '非谓语与语气',
      description: '区分非谓语形式，理解虚拟语气与条件表达。',
      keywords: ['非谓语', '不定式', '动名词', '分词', '虚拟语气']
    }
  ],
  readingScore: [
    {
      id: 'comprehension',
      label: '篇章理解',
      description: '理解段落内容、文章结构及上下文联系。',
      keywords: ['篇章理解', '阅读理解', '阅读基础', '文章理解', '段落理解']
    },
    {
      id: 'sentence',
      label: '长难句理解',
      description: '拆分长句主干、修饰成分和从句，读懂句意。',
      keywords: ['长难句', '复杂句理解', '句子理解', '句意理解']
    },
    {
      id: 'detail',
      label: '细节定位',
      description: '定位题干对应信息，核对细节及同义改写。',
      keywords: ['细节', '定位', '信息提取', '同义替换', '同义改写']
    },
    {
      id: 'inference',
      label: '推理判断',
      description: '依据原文推断隐含信息、作者态度和论证关系。',
      keywords: ['推理', '推断', '作者态度', '隐含', '逻辑判断']
    },
    {
      id: 'main-idea',
      label: '主旨概括',
      description: '概括文章或段落主旨，识别主题与合适标题。',
      keywords: ['主旨', '概括', '标题', '中心思想']
    }
  ],
  listeningScore: [
    {
      id: 'main-idea',
      label: '主旨理解',
      description: '从对话或短文中理解主题与说话目的。',
      keywords: ['主旨', '主题', '整体理解', '听力理解']
    },
    {
      id: 'detail',
      label: '细节捕捉',
      description: '听取时间、地点、人物与数字等关键信息。',
      keywords: ['细节', '关键信息', '数字', '时间信息', '定位']
    },
    {
      id: 'recognition',
      label: '语音辨识',
      description: '听辨连读、弱读等语流现象中的词语。',
      keywords: ['连读', '弱读', '听辨', '语音辨识', '语流']
    },
    {
      id: 'inference',
      label: '意图推断',
      description: '结合语境判断说话人的态度、意图和话语关系。',
      keywords: ['推断', '推理', '态度', '意图', '语气']
    }
  ],
  writingScore: [
    {
      id: 'vocabulary',
      label: '词汇运用',
      description: '用准确、多样且符合语境的词汇表达意思。',
      keywords: ['词汇量', '词汇储备', '词汇运用', '词汇丰富', '用词', '选词', '词汇表达']
    },
    {
      id: 'sentence',
      label: '句式表达',
      description: '组织通顺的句子，灵活使用不同句式与复合句。',
      keywords: [
        '句式',
        '句型',
        '复合句',
        '复杂句',
        '长难句',
        '句子结构',
        '语序',
        '句意传达',
        '表达单一'
      ]
    },
    {
      id: 'grammar',
      label: '语法准确',
      description: '检查时态、主谓一致、词形和标点的准确性。',
      keywords: ['语法', '时态', '主谓一致', '词形', '标点', '冠词']
    },
    {
      id: 'structure',
      label: '篇章结构',
      description: '安排开头、主体与结尾，用衔接表达组织段落。',
      keywords: ['篇章', '结构', '段落', '衔接', '连贯', '连接词', '组织']
    },
    {
      id: 'argument',
      label: '内容论证',
      description: '回应题目要求，围绕观点提供恰当理由和例证。',
      keywords: ['论证', '观点', '论据', '例证', '切题', '内容完整', '内容展开']
    }
  ],
  speakingScore: [
    {
      id: 'vocabulary',
      label: '词汇表达',
      description: '在口头表达中选择合适的词汇传达意思。',
      keywords: ['词汇', '用词', '选词']
    },
    {
      id: 'sentence',
      label: '句式组织',
      description: '用完整、多样的句式组织口头回答。',
      keywords: ['句式', '句型', '句子结构', '句子完整']
    },
    {
      id: 'grammar',
      label: '语法准确',
      description: '根据转写文本检查语法和句子形式。',
      keywords: ['语法', '时态', '主谓一致', '词形']
    },
    {
      id: 'coherence',
      label: '内容连贯',
      description: '根据转写文本检查表达的逻辑、内容与上下文联系。',
      keywords: ['连贯', '逻辑', '内容', '条理', '衔接', '组织']
    }
  ]
}

const CONTEXTS: [AbilityScoreKey, RegExp][] = [
  ['writingScore', /写作|作文|书面表达|翻译/],
  ['readingScore', /阅读|读解/],
  ['listeningScore', /听力|听辨|听音/],
  ['speakingScore', /口语|口头表达/]
]
const PLACEHOLDER =
  /^(?:暂无(?:分析结果|明显薄弱项|反馈|优势|不足)?|尚无(?:分析结果|反馈)?|未评估|无明显(?:薄弱项|问题|不足)?|未发现(?:明显)?(?:薄弱项|问题|不足)|待分析|没有足够(?:数据|依据)|(?:学习)?基础待提升)[。.!！\s]*$/

function entries(value: unknown): string[] {
  if (typeof value === 'string') {
    const text = value.trim()
    if (!text || PLACEHOLDER.test(text)) return []
    if (!text.startsWith('[')) return [text]
  }
  return profileTags(value)
    .map((text) => text.trim())
    .filter((text) => !PLACEHOLDER.test(text))
}

function feedbackEvidence(record: AbilityLearningRecord): AbilityEvidence[] {
  const source = `学习记录 #${record.id}`
  const evidence = (kind: AbilityEvidence['kind'], text: string): AbilityEvidence => ({
    kind,
    text,
    source,
    recordedAt: record.createdAt,
    recordId: record.id
  })
  const result = entries(record.weakPoints).map((text) => evidence('weakness', text))
  const feedback = typeof record.aiFeedback === 'string' ? record.aiFeedback.trim() : ''
  if (!feedback) return result
  try {
    const structured = JSON.parse(feedback)
    for (const text of entries(structured.strengths)) result.push(evidence('strength', text))
    for (const text of entries(structured.weaknesses)) result.push(evidence('weakness', text))
    return result
  } catch {
    /* 普通批改文本继续读取明确评价，不从总分猜测。 */
  }
  const headings =
    /(?:优点|优势|亮点|不足|缺点|薄弱项|待改进|改进建议|建议)(?:\*\*)?\s*[：:]\s*(?:\*\*)?/g
  const matches = [...feedback.matchAll(headings)]
  matches.forEach((match, index) => {
    if (/建议/.test(match[0])) return
    const text = feedback
      .slice(match.index + match[0].length, matches[index + 1]?.index ?? feedback.length)
      .replace(/^[\s；;。*#-]+|[\s；;。*#-]+$/g, '')
    if (text && !PLACEHOLDER.test(text))
      result.push(evidence(/优点|优势|亮点/.test(match[0]) ? 'strength' : 'weakness', text))
  })
  if (matches.some((match) => !/建议/.test(match[0]))) return result

  // 现有批改也会返回无标题的自然段。只保留明确评价，建议及否定歧义不转成个人结论。
  const observed = feedback.split(/建议|下一步|接下来|改进方向/)[0]
  for (const fragment of observed.split(/[，,。；;！？!?\n]+|但是?|不过|然而|却/)) {
    const text = fragment.replace(/^[\s*#-]+|[\s*#-]+$/g, '')
    if (!text || PLACEHOLDER.test(text)) continue
    if (/^(?:请|可(?:以)?|应(?:当|该)?|需要|注意|尝试|多用|加强|提升|确保|避免|务必)/.test(text))
      continue
    if (
      /(?:未|没)(?:发现|见|有).{0,6}(?:错误|不足|问题)|(?:错误|失误)(?:很|较)?少|(?:并不|并非|不是|不显得|没有).{0,3}(?:单一|薄弱|混淆|欠缺|不足)/.test(
        text
      )
    )
      continue
    if (
      /不足|欠缺|薄弱|单一|混淆|错误|不(?:够|熟|清|准|自然|连贯|完整|丰富|恰当|准确)|遗漏|误用|(?:使用|词汇量|词汇储备)(?:较少|偏少)/.test(
        text
      )
    ) {
      result.push(evidence('weakness', text))
    } else if (
      !/不|未|无|没|非|欠|缺|有待/.test(text) &&
      /丰富|充足|准确|清晰|自然|连贯|完整|多样|恰当|到位|扎实|熟练|流畅/.test(text)
    ) {
      result.push(evidence('strength', text))
    }
  }
  return result
}

export const KNOWLEDGE_STATE_LABELS: Record<KnowledgeState, string> = {
  strength: '优势',
  weakness: '待加强',
  mixed: '表现有差异',
  unknown: '待评估'
}

/** 展开教学目录，并只将可追溯的个人标签或本类练习反馈附到对应知识点。 */
export function personalAbilityKnowledge(
  profile: Partial<StudentProfile> | null,
  records: AbilityLearningRecord[] = [],
  studentId: string | undefined = profile?.studentId
): AbilityKnowledgeBranch[] {
  const branches = profileAbilities(profile).map((dimension) => ({
    ...dimension,
    points: POINTS[dimension.key].map((point) => ({
      id: `${dimension.key}:${point.id}`,
      label: point.label,
      description: point.description,
      state: 'unknown' as KnowledgeState,
      evidence: [] as AbilityEvidence[]
    }))
  }))
  function attach(branch: AbilityKnowledgeBranch, evidence: AbilityEvidence, allowOther: boolean) {
    // 当前口语链路只有转写文本，原始反馈中的声学描述也不能作为已评估结论展示。
    if (
      branch.key === 'speakingScore' &&
      /发音|音准|重音|语调|语速|停顿|音色|声学/.test(evidence.text)
    )
      return
    const definitions = POINTS[branch.key]
    const matches = branch.points.filter((_, index) =>
      definitions[index]?.keywords.some((word) => evidence.text.includes(word))
    )
    if (!matches.length && allowOther) {
      let other = branch.points.find((point) => point.id === `${branch.key}:other`)
      if (!other) {
        other = {
          id: `${branch.key}:other`,
          label: '其他反馈',
          description: '本类学习中其他已记录的具体反馈。',
          state: 'unknown',
          evidence: []
        }
        branch.points.push(other)
      }
      matches.push(other)
    }
    for (const point of matches) {
      if (
        !point.evidence.some(
          (item) =>
            item.kind === evidence.kind &&
            item.text === evidence.text &&
            item.source === evidence.source
        )
      )
        point.evidence.push(evidence)
    }
  }
  for (const kind of ['strength', 'weakness'] as const) {
    for (const text of entries(kind === 'strength' ? profile?.strengths : profile?.weaknesses)) {
      const scopes = CONTEXTS.filter(([, pattern]) => pattern.test(text)).map(([key]) => key)
      // 没有练习场景时，“语法基础”等标签只指向语法，不能直接当成写作语法表现。
      if (!scopes.length && /语法/.test(text)) scopes.push('grammarScore')
      const targets = scopes.length
        ? branches.filter((branch) => scopes.includes(branch.key))
        : branches.filter(
            (branch) => branch.key !== 'speakingScore' && branch.key !== 'listeningScore'
          )
      for (const branch of targets)
        attach(
          branch,
          {
            kind,
            text,
            source: scopes.length ? '个人画像' : '个人画像 · 相关线索',
            recordedAt: profile?.diagnosedAt
          },
          scopes.length > 0
        )
    }
  }
  for (const record of records) {
    if (
      !record ||
      !studentId ||
      record.studentId !== studentId ||
      !Number.isInteger(record.id) ||
      record.id <= 0
    )
      continue
    const branch = branches.find((item) => item.taskTypes.includes(record.taskType))
    if (branch) for (const evidence of feedbackEvidence(record)) attach(branch, evidence, true)
  }
  for (const branch of branches)
    for (const point of branch.points) {
      const kinds = new Set(point.evidence.map((item) => item.kind))
      point.state =
        kinds.size > 1
          ? 'mixed'
          : kinds.has('weakness')
            ? 'weakness'
            : kinds.has('strength')
              ? 'strength'
              : 'unknown'
      point.evidence.sort((a, b) => (b.recordedAt || '').localeCompare(a.recordedAt || ''))
    }
  return branches
}

export function pointEvidence(points: AbilityKnowledgePoint[], kind: AbilityEvidence['kind']) {
  return points.flatMap((point) =>
    point.evidence
      .filter((item) => item.kind === kind)
      .map((evidence) => ({ ...evidence, pointId: point.id, pointLabel: point.label }))
  )
}
