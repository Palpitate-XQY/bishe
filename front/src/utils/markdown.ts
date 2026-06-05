import DOMPurify from 'dompurify'
import { marked } from 'marked'

marked.setOptions({
  gfm: true,
  breaks: true,
})

const ALLOWED_TAGS = new Set([
  'a',
  'b',
  'blockquote',
  'br',
  'code',
  'del',
  'em',
  'figure',
  'h1',
  'h2',
  'h3',
  'h4',
  'h5',
  'h6',
  'hr',
  'i',
  'img',
  'input',
  'li',
  'ol',
  'p',
  'pre',
  'strong',
  'table',
  'tbody',
  'td',
  'th',
  'thead',
  'tr',
  'ul',
])

const DROP_TAGS = new Set(['script', 'style', 'iframe', 'object', 'embed', 'link', 'meta', 'svg', 'math'])
const ALLOWED_ATTRS = new Set([
  'align',
  'alt',
  'checked',
  'colspan',
  'disabled',
  'height',
  'href',
  'loading',
  'rel',
  'rowspan',
  'src',
  'target',
  'title',
  'type',
  'width',
])
const SAFE_URI_PATTERN = /^(?:(?:https?|mailto|tel):|[^a-z]|[a-z+.-]+(?:[^a-z+.-:]|$))/i

function normalizeMarkdown(markdown: string): string {
  let text = markdown.trim()

  // 移除大模型可能生成的额外 markdown 代码块包裹 (```markdown ... ```)
  const codeBlockPattern = /^```(?:markdown|md|html)?\s*\n([\s\S]*?)\n```$/i
  const match = text.match(codeBlockPattern)
  if (match) {
    text = match[1]
  }

  return text
    .replace(/\\n/g, '\n')
    .replace(/\r\n/g, '\n')
    .split('\n')
    .map((line) =>
      line.replace(/^\s{1,8}(?=(#{1,6}\s|[-*+]\s|>\s|\d+\.\s|\|))/u, ''),
    )
    .join('\n')
    .trim()
}

function isSafeUrl(value: string): boolean {
  const url = value.trim()
  if (!url) return false

  const compact = url.replace(/^<|>$/gu, '').replace(/[\u0000-\u001F\u007F\s]+/gu, '')
  if (/^(javascript|data|vbscript):/iu.test(compact)) {
    return false
  }

  return (
    url.startsWith('#') ||
    url.startsWith('/') ||
    url.startsWith('./') ||
    url.startsWith('../') ||
    /^(https?:|mailto:|tel:)/iu.test(url) ||
    !/^[a-z][a-z\d+.-]*:/iu.test(url)
  )
}

function stripUnsafeMarkdownLinks(markdown: string): string {
  return markdown.replace(
    /(!?)\[([^\]\n]*)\]\(\s*(<[^>\n]+>|[^)\s\n]+)(?:\s+(?:"[^"\n]*"|'[^'\n]*'|\([^)\n]*\)))?\s*\)/gu,
    (match, _bang: string, label: string, rawUrl: string) => {
      const url = rawUrl.replace(/^<|>$/gu, '')
      return isSafeUrl(url) ? match : label
    },
  )
}

function decorateRenderedHtml(html: string): string {
  if (typeof DOMParser === 'undefined') {
    return html
  }

  const document = new DOMParser().parseFromString(`<div>${html}</div>`, 'text/html')
  const root = document.body.firstElementChild
  if (!root) return ''

  root.querySelectorAll('a[href]').forEach((link) => {
    link.setAttribute('target', '_blank')
    link.setAttribute('rel', 'noopener noreferrer')
  })

  root.querySelectorAll('img[src]').forEach((image) => {
    image.setAttribute('loading', 'lazy')
  })

  root.querySelectorAll('input').forEach((input) => {
    if (input.getAttribute('type') !== 'checkbox') {
      input.remove()
      return
    }
    input.setAttribute('disabled', 'true')
  })

  return root.innerHTML
}

function sanitizeRenderedHtml(html: string): string {
  if (!html.trim()) return ''
  const cleanHtml = DOMPurify.sanitize(html, {
    ALLOW_DATA_ATTR: false,
    ALLOWED_ATTR: Array.from(ALLOWED_ATTRS),
    ALLOWED_TAGS: Array.from(ALLOWED_TAGS),
    ALLOWED_URI_REGEXP: SAFE_URI_PATTERN,
    FORBID_TAGS: Array.from(DROP_TAGS),
  })

  return decorateRenderedHtml(cleanHtml)
}

export function renderMarkdown(markdown?: string | null): string {
  const content = (markdown || '').trim()
  if (!content) {
    return ''
  }

  const normalized = stripUnsafeMarkdownLinks(normalizeMarkdown(content))
  const rendered = marked.parse(normalized, { async: false }) as string
  return sanitizeRenderedHtml(rendered)
}

export function renderMarkdownContent(markdown?: string | null, html?: string | null): string {
  const markdownHtml = renderMarkdown(markdown)
  if (markdownHtml) {
    return markdownHtml
  }

  return sanitizeRenderedHtml(html || '')
}

export function renderSummaryMarkdown(summaryHtml?: string | null, summaryMarkdown?: string | null): string {
  const markdown = (summaryMarkdown || '').trim()
  if (markdown) {
    return renderMarkdownContent(markdown, summaryHtml)
  }

  return renderMarkdown(summaryHtml)
}

export function markdownToPlainText(markdown?: string | null, html?: string | null): string {
  const rendered = renderMarkdownContent(markdown, html)
  if (!rendered) {
    return ''
  }

  if (typeof DOMParser !== 'undefined') {
    const document = new DOMParser().parseFromString(rendered, 'text/html')
    return document.body.textContent?.replace(/\s+/gu, ' ').trim() || ''
  }

  return rendered
    .replace(/<br\s*\/?>/giu, '\n')
    .replace(/<\/(p|li|h[1-6])>/giu, '\n')
    .replace(/<[^>]+>/gu, '')
    .replace(/\s+/gu, ' ')
    .trim()
}
