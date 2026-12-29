/**
 * 主题切换（暗色 / 亮色）
 *
 * 用 CSS 自定义属性 + html[data-theme] 切换。
 * 选择 localStorage 持久化，避免每次刷新都重置。
 *
 * 关键：SSR 期间不能访问 localStorage，所以首帧用默认主题，
 * 客户端 hydration 后再读取用户偏好 —— 否则会 hydration mismatch。
 */
export type Theme = 'dark' | 'light'

const THEME_KEY = 'nebula-theme'

export function useTheme() {
  const theme = ref<Theme>('dark')

  function apply(t: Theme) {
    if (!import.meta.client) return
    document.documentElement.setAttribute('data-theme', t)
    theme.value = t
  }

  function toggle() {
    const next: Theme = theme.value === 'dark' ? 'light' : 'dark'
    apply(next)
    if (import.meta.client) localStorage.setItem(THEME_KEY, next)
  }

  onMounted(() => {
    const saved = localStorage.getItem(THEME_KEY)
    if (saved === 'light' || saved === 'dark') apply(saved)
  })

  return { theme, toggle }
}
