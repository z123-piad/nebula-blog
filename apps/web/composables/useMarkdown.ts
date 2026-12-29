/**
 * Markdown 渲染。
 *
 * <p>用 marked 而不是自己写解析器 —— 自己写的 markdown 解析器
 * 有无穷无尽的边界情况，不值得。
 *
 * <p>安全说明：这里用的是 marked 的默认输出，**不做 HTML 转义**。
 * 因为内容是作者本人写的（后台编辑），不是用户评论。
 * 如果以后开放评论，必须加 sanitize。
 *
 * @author nebula
 */
import { marked } from 'marked'

// 关闭 marked 的换行自动转换，保持 Markdown 语义
marked.setOptions({ breaks: false, gfm: true })

/**
 * 把 Markdown 字符串渲染成 HTML。
 *
 * @param markdown 原始 Markdown 文本
 * @returns HTML 字符串，可直接用 v-html 插入
 */
export function renderMarkdown(markdown: string): string {
  if (!markdown) return ''
  // marked.parse 返回 string | Promise<string>，同步场景下是 string
  return marked.parse(markdown) as string
}

/**
 * 从正文里提取第一段非空文字作为摘要。
 *
 * <p>用于「文章没写摘要」的兜底情况。
 */
export function extractExcerpt(markdown: string, maxLength = 120): string {
  if (!markdown) return ''
  const plain = markdown
    .replace(/```[\s\S]*?```/g, '')   // 去代码块
    .replace(/[#*`>_~-]/g, '')        // 去 Markdown 符号
    .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1')  // 链接只留文字
    .replace(/\s+/g, ' ')
    .trim()

  return plain.length > maxLength ? plain.slice(0, maxLength) + '…' : plain
}
