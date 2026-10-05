import { marked } from 'marked'
import DOMPurify from 'dompurify'

/** 引用条目最小接口（与后端 CitationItem 对齐的字段子集） */
export interface CitationLike {
  index: number
  [key: string]: unknown
}

// GFM 表格/删除线 + 单换行即换行，贴合聊天场景
marked.setOptions({ gfm: true, breaks: true })

// 所有链接强制新窗口打开并去引用，防钓鱼与回流
DOMPurify.addHook('afterSanitizeAttributes', (node: Element) => {
  if (node.tagName === 'A') {
    node.setAttribute('target', '_blank')
    node.setAttribute('rel', 'noopener noreferrer')
  }
})

const PURIFY_CONFIG = {
  // 允许引用徽标的 data-cite 属性（配合行内上标徽标）
  ADD_ATTR: ['data-cite', 'target', 'rel']
}

/**
 * Markdown → 安全 HTML。流式过程中逐次重渲染整段文本即可，
 * marked 对未闭合的代码块/表格会尽力渲染，不会抛错。
 */
export function renderMarkdown(text: string | null | undefined): string {
  if (text == null || text === '') return ''
  const html = marked.parse(String(text)) as string
  return DOMPurify.sanitize(html, PURIFY_CONFIG)
}

/**
 * 把与引用列表匹配的 [n] 替换为行内上标徽标（先于 markdown 渲染，
 * marked 会把这段内联 HTML 原样保留，再经 DOMPurify 清洗）。
 */
export function linkCitations(text: string | null | undefined, citations: CitationLike[]): string {
  if (text == null) return ''
  if (!citations || !citations.length) return String(text)
  const known = new Set(citations.map((c) => c.index))
  return String(text).replace(/\[(\d{1,3})\]/g, (match, num) => {
    const index = parseInt(num, 10)
    return known.has(index) ? `<sup class="cite-badge" data-cite="${index}">${index}</sup>` : match
  })
}
