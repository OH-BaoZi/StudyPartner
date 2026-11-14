export function resolveLearningMode(module, taskName = '') {
  const name = String(taskName || '').toLowerCase()
  const type = String(module || '').toUpperCase()
  if (type === 'WRITING') {
    if (['句式升级', '句子升级', '句式改写', '句子改写', '改写句子', '句式训练', '句型升级'].some(word => name.includes(word))) return 'SENTENCE_UPGRADE'
    if (name.includes('范文') || name.includes('精读')) return 'MODEL_READING'
    if (name.includes('段落') || name.includes('paragraph')) return 'PARAGRAPH'
    if (['小作文', 'task 1', 'task1', '图表', '书信', '邀请函', '邀请信', '通知', '邮件'].some(word => name.includes(word))) return 'SMALL_ESSAY'
    return 'FULL_ESSAY'
  }
  if (type === 'VOCABULARY') {
    if (name.includes('复数')) return 'PLURAL'
    if (name.includes('词形') || name.includes('构词')) return 'WORD_FORM'
    if (name.includes('拼写') || name.includes('听写')) return 'SPELLING'
    if (name.includes('搭配') || name.includes('短语')) return 'COLLOCATION'
    if (name.includes('语境') || name.includes('例句')) return 'CONTEXT'
    return 'RECOGNITION'
  }
  if (type === 'LISTENING') {
    if (name.includes('精听') || name.includes('听写')) return 'DICTATION'
    if (name.includes('同义') || name.includes('替换')) return 'PARAPHRASE'
    if (name.includes('主旨')) return 'MAIN_IDEA'
    if (name.includes('细节')) return 'DETAIL'
    return 'COMPREHENSION'
  }
  if (type === 'SPEAKING') {
    if (name.includes('朗读') || name.includes('read aloud')) return 'READ_ALOUD'
    if (name.includes('看图') || name.includes('图片')) return 'PICTURE_DESCRIPTION'
    if (name.includes('情景') || name.includes('角色')) return 'ROLE_PLAY'
    if (name.includes('复述') || name.includes('跟读')) return 'RETELLING'
    return 'TOPIC_RESPONSE'
  }
  if (type === 'READING') {
    if (name.includes('选词填空')) return 'WORD_BANK'
    if (name.includes('长难句')) return 'SENTENCE_ANALYSIS'
    if (name.includes('新闻')) return 'NEWS'
    if (name.includes('技巧') || name.includes('方法')) return 'STRATEGY'
    return 'COMPREHENSION'
  }
  if (type === 'GRAMMAR') {
    if (name.includes('非谓语')) return 'NONFINITE'
    if (name.includes('冠词')) return 'ARTICLES'
    if (name.includes('虚拟')) return 'SUBJUNCTIVE'
    if (name.includes('时态')) return 'TENSE'
    if (name.includes('定语从句')) return 'RELATIVE_CLAUSE'
    if (name.includes('从句')) return 'CLAUSE'
    if (name.includes('填空')) return 'CLOZE'
    return 'MIXED'
  }
  return 'GENERAL'
}

export function learningModeLabel(mode) {
  return {
    PLURAL: '名词复数', WORD_FORM: '词形变化', WORD_BANK: '选词填空', READ_ALOUD: '短文朗读', NONFINITE: '非谓语动词', ARTICLES: '冠词',
    RECOGNITION: '词义识别', SPELLING: '拼写听写', COLLOCATION: '固定搭配', CONTEXT: '语境辨析',
    DICTATION: '精听听写', PARAPHRASE: '同义替换', MAIN_IDEA: '主旨理解', DETAIL: '细节定位', COMPREHENSION: '综合理解',
    PICTURE_DESCRIPTION: '看图描述', ROLE_PLAY: '情景角色扮演', RETELLING: '复述跟读', TOPIC_RESPONSE: '主题表达',
    SENTENCE_ANALYSIS: '长难句分析', NEWS: '新闻阅读', STRATEGY: '阅读技巧',
    PARAGRAPH: '议论段落', SENTENCE_UPGRADE: '句式升级', MODEL_READING: '范文精读', SMALL_ESSAY: '小作文', FULL_ESSAY: '篇章写作',
    SUBJUNCTIVE: '虚拟语气', TENSE: '时态综合', RELATIVE_CLAUSE: '定语从句', CLAUSE: '从句分析', CLOZE: '语法填空', MIXED: '语法综合'
  }[mode] || '专项训练'
}
