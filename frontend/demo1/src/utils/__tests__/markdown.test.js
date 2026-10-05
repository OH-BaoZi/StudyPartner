// @vitest-environment jsdom
import { describe, it, expect } from 'vitest'
import { renderMarkdown, linkCitations } from '../markdown'

describe('linkCitations', () => {
  it('把与引用列表匹配的 [n] 替换为上标徽标', () => {
    const out = linkCitations('虚拟语气 [1] 很重要，见 [2]。', [
      { index: 1, title: 'A' },
      { index: 2, title: 'B' }
    ])
    expect(out).toContain('<sup class="cite-badge" data-cite="1">1</sup>')
    expect(out).toContain('<sup class="cite-badge" data-cite="2">2</sup>')
    expect(out).not.toContain('[1]')
  })

  it('不在引用列表中的编号保持原样（防误伤普通文本）', () => {
    const out = linkCitations('矩阵记法 A[3] 不应被替换', [{ index: 1 }])
    expect(out).toBe('矩阵记法 A[3] 不应被替换')
  })

  it('无引用列表时原文返回', () => {
    expect(linkCitations('普通 [1] 文本', [])).toBe('普通 [1] 文本')
    expect(linkCitations(null, [{ index: 1 }])).toBe('')
  })

  it('三位数编号可匹配', () => {
    const out = linkCitations('见 [100]', [{ index: 100 }])
    expect(out).toContain('data-cite="100"')
  })
})

describe('renderMarkdown', () => {
  it('基础 markdown 渲染：粗体/标题/列表', () => {
    const html = renderMarkdown('**重点**\n\n## 标题\n\n- 项一')
    expect(html).toContain('<strong>重点</strong>')
    expect(html).toContain('<h2>标题</h2>')
    expect(html).toContain('<li>项一</li>')
  })

  it('XSS 注入被 DOMPurify 清洗', () => {
    const html = renderMarkdown('hello <script>alert(1)</script> <img src=x onerror=alert(1)>')
    expect(html).not.toContain('<script>')
    expect(html).not.toContain('onerror')
  })

  it('链接强制新窗口打开', () => {
    const html = renderMarkdown('[资料](https://example.com)')
    expect(html).toContain('target="_blank"')
    expect(html).toContain('rel="noopener noreferrer"')
  })

  it('空输入返回空串', () => {
    expect(renderMarkdown('')).toBe('')
    expect(renderMarkdown(null)).toBe('')
  })
})
