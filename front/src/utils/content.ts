/**
 * Convert stored rich content to safe display text for resident-facing pages.
 */
export function richContentToPlainText(content?: string | null, contentHtml?: string | null): string {
  const plain = content?.trim()
  if (plain) {
    return plain
  }

  const html = contentHtml?.trim()
  if (!html) {
    return ''
  }

  if (typeof DOMParser !== 'undefined') {
    const doc = new DOMParser().parseFromString(html, 'text/html')
    return doc.body.textContent?.trim() || ''
  }

  return html
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/<\/p>/gi, '\n')
    .replace(/<[^>]+>/g, '')
    .replace(/\n{3,}/g, '\n\n')
    .trim()
}
