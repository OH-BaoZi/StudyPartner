export function resolveLearningMode(module, taskName = '') {
  const name = String(taskName || '').toLowerCase()
  const type = String(module || '').toUpperCase()
  if (type === 'VOCABULARY') {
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
    if (name.includes('看图') || name.includes('图片')) return 'PICTURE_DESCRIPTION'
    if (name.includes('情景') || name.includes('角色')) return 'ROLE_PLAY'
    if (name.includes('复述') || name.includes('跟读')) return 'RETELLING'
    return 'TOPIC_RESPONSE'
  }
  if (type === 'READING') {
    if (name.includes('长难句')) return 'SENTENCE_ANALYSIS'
    if (name.includes('新闻')) return 'NEWS'
    if (name.includes('技巧') || name.includes('方法')) return 'STRATEGY'
    return 'COMPREHENSION'
  }
  if (type === 'GRAMMAR') {
    if (name.includes('虚拟')) return 'SUBJUNCTIVE'
    if (name.includes('时态')) return 'TENSE'
    if (name.includes('从句')) return 'CLAUSE'
    if (name.includes('填空')) return 'CLOZE'
    return 'MIXED'
  }
  return 'GENERAL'
}

export function learningModeLabel(mode) {
  return {
    RECOGNITION: '词义识别', SPELLING: '拼写听写', COLLOCATION: '固定搭配', CONTEXT: '语境辨析',
    DICTATION: '精听听写', PARAPHRASE: '同义替换', MAIN_IDEA: '主旨理解', DETAIL: '细节定位', COMPREHENSION: '综合理解',
    PICTURE_DESCRIPTION: '看图描述', ROLE_PLAY: '情景角色扮演', RETELLING: '复述跟读', TOPIC_RESPONSE: '主题表达',
    SENTENCE_ANALYSIS: '长难句分析', NEWS: '新闻阅读', STRATEGY: '阅读技巧',
    SUBJUNCTIVE: '虚拟语气', TENSE: '时态综合', CLAUSE: '从句分析', CLOZE: '语法填空', MIXED: '语法综合'
  }[mode] || '专项训练'
}
