export const formatTime = (time) => {
  if (!time) return ''
  const date = new Date(time)
  const now = new Date()
  const diff = now.getTime() - date.getTime()
  if (diff < 3600000) return Math.floor(diff / 60000) + '分钟前'
  if (diff < 86400000) return Math.floor(diff / 3600000) + '小时前'
  return date.toLocaleDateString()
}

export const deltaTrend = (d) => {
  if (d.before == null) return 'new'
  return d.after > d.before ? 'up' : d.after < d.before ? 'down' : 'flat'
}
export const deltaTrendText = (d) => {
  const trend = deltaTrend(d)
  if (trend === 'new') return '新记录'
  if (trend === 'up') return `↑${d.after - d.before}`
  if (trend === 'down') return `↓${d.before - d.after}`
  return '持平'
}

// 正文里是否真的引用了来源（出现与引用列表匹配的 [n]）；
// 没有时把面板标题改为"本次检索过的资料"，避免"展示了引用却无标记"的观感矛盾
const citesInBody = (msg) => {
  if (!msg?.citations || !msg.citations.length) return false
  const known = new Set(msg.citations.map((c) => c.index))
  const regex = /\[(\d{1,3})\]/g
  let m
  while ((m = regex.exec(msg.content || '')) !== null) {
    if (known.has(parseInt(m[1], 10))) return true
  }
  return false
}
export const citationsTitle = (msg) => (citesInBody(msg) ? '参考来源' : '本次检索过的资料')

const TYPE_LABELS = {
  READING: '阅读',
  LISTENING: '听力',
  GRAMMAR: '语法',
  TRANSCRIPT: '听力文稿'
}
export const typeLabel = (type) => TYPE_LABELS[type] || ''

const MODE_LABELS = {
  HYBRID: '向量+关键词混合检索',
  VECTOR: '向量语义检索',
  KEYWORD: '关键词检索',
  FALLBACK_POPULAR: '未命中（热门推荐不作为证据）',
  EMPTY: '未检索到资料'
}
// 检索步骤详情 → 一行可读文本，让"怎么检的、命中几条"可见
export const stepDetailText = (detail) => {
  if (!detail) return ''
  const mode = MODE_LABELS[detail.mode] || '资料检索'
  const query = detail.query ? `检索「${detail.query}」` : '检索资料库'
  const found = detail.found != null ? `命中 ${detail.found} 条` : ''
  const reasons = {
    VECTOR_DISABLED: '按配置使用关键词检索',
    VECTOR_STORE_UNAVAILABLE: '向量服务未启用',
    EMBEDDING_UNAVAILABLE: 'Embedding 不可用，已降级',
    VECTOR_SEARCH_FAILED: '向量检索失败，已降级',
    INDEX_EMPTY: '向量索引为空',
    VECTOR_NO_MATCH: '向量检索未命中'
  }
  return [query, mode, found, reasons[detail.degradationReason]].filter(Boolean).join(' · ')
}

export const formatSize = (bytes) => {
  if (!bytes) return ''
  if (bytes < 1024) return bytes + 'B'
  if (bytes < 1048576) return (bytes / 1024).toFixed(1) + 'KB'
  return (bytes / 1048576).toFixed(1) + 'MB'
}
