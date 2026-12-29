/**
 * Markdown 渲染工具
 *
 * 用 marked 而不是自己写解析器 —— Markdown 有无穷无尽的边界情况。
 *
 * 安全说明：当前不做 HTML 转义，因为内容是作者本人在后台写的，
 * 不是用户评论。如果将来开放评论，必须加 sanitize（DOMPurify）。
 */
import { marked } from 'marked'

/** 渲染 Markdown 为 HTML 字符串 */
export function renderMarkdown(src: string): string {
  if (!src) return ''
  return marked.parse(src, {
    gfm: true,        // GitHub 风格：表格、任务列表、删除线
    breaks: false,    // 保留换行语义，符合标准 Markdown
    pedantic: false
  }) as string
}

/** 从 Markdown 中提取纯文本摘要（去掉所有标记） */
export function extractText(src: string, maxLen = 160): string {
  if (!src) return ''
  return src
    .replace(/```[\s\S]*?```/g, ' ')   // 代码块
    .replace(/`[^`]*`/g, ' ')          // 行内代码
    .replace(/!\[[^\]]*\]\([^)]*\)/g, ' ')  // 图片
    .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1') // 链接保留文字
    .replace(/[#>*_~\-]+/g, ' ')       // 标记符号
    .replace(/\|/g, ' ')               // 表格分隔
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, maxLen)
}

/** 生成摘要：优先用 explicit summary，否则从正文提取 */
export function extractExcerpt(src: string, maxLen = 160): string {
  return extractText(src, maxLen)
}

/**
 * 估算阅读时长（分钟）
 *
 * 中文按 400 字/分钟，英文按 200 词/分钟。
 * 混合内容取两者的加权值 —— 简单起见用字数/400。
 */
export function estimateReadMinutes(src: string): number {
  if (!src) return 1
  const text = extractText(src, 100000)
  // 中文字符 + 英文单词数
  const cjk = (text.match(/[\u4e00-\u9fa5]/g) || []).length
  const words = (text.replace(/[\u4e00-\u9fa5]/g, ' ').match(/[a-zA-Z]+/g) || []).length
  const minutes = Math.ceil(cjk / 400 + words / 200)
  return Math.max(1, minutes)
}

export interface TocItem {
  level: number
  text: string
  id: string
}

/**
 * 从 Markdown 提取标题生成目录
 *
 * 只取 h2/h3（h1 是文章标题，不进目录）。
 * id 用标题文本生成，保证点击能跳转到对应锚点。
 */
export function extractToc(src: string): TocItem[] {
  if (!src) return []
  const items: TocItem[] = []
  const seen = new Map<string, number>()

  const lines = src.split('\n')
  let inCode = false

  for (const line of lines) {
    // 跳过代码块内的内容（代码块里的 # 不是标题）
    if (line.trimStart().startsWith('```')) {
      inCode = !inCode
      continue
    }
    if (inCode) continue

    const m = /^(#{2,3})\s+(.+)$/.exec(line.trim())
    if (!m) continue
    // 只有匹配到时 m[1]、m[2] 才存在；TS 的 RegExpExecArray 是 string[]，
    // 索引访问按 strictNullChecks 会推成 string | undefined，这里显式收窄
    const hash = m[1] ?? ''
    const raw = m[2] ?? ''

    const level = hash.length
    const text = raw.replace(/[*_`~]/g, '').trim()

    // 生成唯一 id（同名标题加序号）
    let id = text.toLowerCase().replace(/[^\w\u4e00-\u9fa5]+/g, '-').replace(/^-+|-+$/g, '')
    if (!id) id = 'section'
    const count = seen.get(id) ?? 0
    seen.set(id, count + 1)
    if (count > 0) id = `${id}-${count}`

    items.push({ level, text, id })
  }

  return items
}
