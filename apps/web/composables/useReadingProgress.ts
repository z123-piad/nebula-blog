/**
 * 阅读进度条
 *
 * 在页面顶部渲染一条细线，随滚动填充。
 * 用 rAF 节流，避免 scroll 事件触发过多重排。
 */
export function useReadingProgress() {
  const progress = ref(0)

  function update() {
    if (!import.meta.client) return
    const doc = document.documentElement
    const scrollTop = doc.scrollTop || document.body.scrollTop
    const height = doc.scrollHeight - doc.clientHeight
    progress.value = height > 0 ? Math.min(1, scrollTop / height) : 0
  }

  onMounted(() => {
    update()
    window.addEventListener('scroll', onScroll, { passive: true })
    window.addEventListener('resize', onScroll, { passive: true })
  })

  onBeforeUnmount(() => {
    if (!import.meta.client) return
    window.removeEventListener('scroll', onScroll)
    window.removeEventListener('resize', onScroll)
  })

  let ticking = false
  function onScroll() {
    if (ticking) return
    ticking = true
    requestAnimationFrame(() => {
      update()
      ticking = false
    })
  }

  return { progress }
}
