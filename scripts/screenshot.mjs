/**
 * 页面截图脚本
 *
 * 思路：让 Nuxt 在服务端把页面渲染成完整 HTML + 内联 CSS，
 * 再交给一个轻量的 HTML→PNG 渲染器。
 *
 * 为什么不装 Playwright/Puppeteer：
 * - 需要下载几百 MB 的 Chromium
 * - 这台机器网络走代理，下载容易失败
 * - 一次性截图不值得为它装一整套依赖
 *
 * 用 puppeteer-core + 系统 Firefox 也不行：Firefox 的自动化协议和 Chromium 不同。
 *
 * 最终方案：render-to-png.mjs 用系统 Firefox 的 headless 模式截图。
 * Firefox 支持 `--screenshot` 参数，可以直接把 URL 截成 PNG，
 * 不需要任何 Node 依赖。
 */
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { mkdir, stat } from 'node:fs/promises'
import path from 'node:path'

const run = promisify(execFile)

const BASE = process.env.SHOT_BASE || 'http://localhost:3000'
const OUT_DIR = process.env.SHOT_DIR || '/tmp/nebula-shots'
const WIDTH = 1280
const HEIGHT = 900

/** 要截图的页面 */
const PAGES = [
  { name: '01-home', path: '/', desc: '首页：文章列表 + 搜索 + 标签' },
  { name: '02-article', path: '/article/java-25-what-is-new', desc: '文章详情：目录 + 进度条 + 上下篇' },
  { name: '03-write', path: '/write', desc: '写文章：表单 + 实时预览' },
  { name: '04-about', path: '/about', desc: '关于页' },
  { name: '05-404', path: '/no-such-page', desc: '404 页面' }
]

async function findFirefox() {
  // snap 版 Firefox 必须用绝对路径，否则 --profile 会报 "Could not find profile folder"
  const candidates = [
    '/snap/firefox/current/usr/lib/firefox/firefox',
    '/snap/firefox/8819/usr/lib/firefox/firefox',
    '/usr/bin/firefox',
    'firefox'
  ]
  for (const c of candidates) {
    try {
      await run(c, ['--version'], { timeout: 8000 })
      return c
    } catch {
      continue
    }
  }
  throw new Error('找不到 Firefox')
}

async function shot(firefox, page) {
  const url = BASE + page.path
  const out = path.join(OUT_DIR, `${page.name}.png`)

  // 每张图用独立 profile，避免 Firefox 的 profile 锁冲突
  const profileDir = `/tmp/ff-shot-${page.name}`
  await mkdir(profileDir, { recursive: true })

  const args = [
    '--headless',
    '--width', String(WIDTH),
    '--height', String(HEIGHT),
    '--profile', profileDir,
    '--screenshot', out,
    '--window-size', `${WIDTH},${HEIGHT}`,
    url
  ]

  try {
    await run(firefox, args, {
      timeout: 60000,
      env: { ...process.env, MOZ_HEADLESS: '1' }
    })

    // Firefox 返回 0 不代表写了文件，必须检查
    await stat(out)
    return { ...page, ok: true, out }
  } catch (e) {
    return { ...page, ok: false, error: String(e.message || e).slice(0, 200) }
  }
}

async function main() {
  await mkdir(OUT_DIR, { recursive: true })

  console.log(`Firefox 截图 → ${OUT_DIR}`)
  console.log(`目标站点: ${BASE}\n`)

  const firefox = await findFirefox()
  console.log(`使用: ${firefox}\n`)

  const results = []
  for (const p of PAGES) {
    process.stdout.write(`  ${p.name.padEnd(14)} ${p.path.padEnd(40)} `)
    const r = await shot(firefox, p)
    results.push(r)
    console.log(r.ok ? '✅' : `❌ ${r.error}`)
  }

  console.log('\n=== 结果 ===')
  for (const r of results) {
    if (r.ok) console.log(`  ${r.out}`)
  }

  const failed = results.filter((r) => !r.ok)
  if (failed.length) {
    console.log('\n失败的页面:')
    for (const f of failed) console.log(`  ${f.name}: ${f.error}`)
    process.exitCode = 1
  }
}

main().catch((e) => {
  console.error('脚本失败:', e)
  process.exit(1)
})
