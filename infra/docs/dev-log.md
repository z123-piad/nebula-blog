# 开发日志

按时间倒序记录开发过程中的决策、踩坑和解决办法。
目的是**下次遇到同样的问题不用重新踩一遍**。

---

## 2026-12-29 — M0 到 M1：从零到功能完整

### 环境准备

**apt 换源**：清华源对 `.deb` 文件返回 403，改用阿里云源。

```bash
# /etc/apt/sources.list.d/ubuntu.sources
URIs: https://mirrors.aliyun.com/ubuntu/
```

**装 JDK 25 + Maven**：

```bash
sudo apt install openjdk-25-jdk maven
```

验证：`java -version` → `openjdk 25.0.5.1`，`mvn -v` → `Apache Maven 3.8.7`。

### 坑 1：8080 端口被占

```
Caused by: java.net.BindException: 地址已在使用
```

这台机器上 8080 被 SeaWeedFS 占了（`/usr/bin/weed server`）。

**解决**：后端改到 8088。

```yaml
server:
  port: 8088
```

**教训**：起服务前先 `ss -tlnp | grep <端口>` 看一眼，比事后查日志快。

### 坑 2：GitHub SSH 走不通

症状：`ssh -T *** protected]` 超时。

诊断过程：

| 测试 | 结果 |
|---|---|
| `curl -x http://127.0.0.1:7890 https://github.com` | ✅ 200 |
| `nc -X connect -x 127.0.0.1:7890 github.com 22` | ⚠️ 返回假 banner `SSH-2.0-f2a366d0` |
| 直连 `github.com:22` | ❌ 超时 |

**根因**：flclash 代理只转发 HTTP/HTTPS，不转发 SSH（TCP 原始流量）。
`f2a366d0` 不是合法 SSH 版本号，是代理自己编的。

**结论**：SSH 这条路走不通，转用 HTTPS + PAT。

### 坑 3：PAT 认证 401（未解决）

两把 token 都 401：

- `ghp_3VSCZ...` → 401
- `ghp_jvUgw...` → 401

**关键诊断**：`/rate_limit` 返回 200，但 `x-oauth-scopes: None`。

这说明 **token 能通过认证，但没有绑定任何 scope**。
classic token 改 scope **必须点「重新生成令牌」**，只改勾选框不生效。

**状态**：待用户重新生成 token。

### 坑 4：Nuxt composable 自动导入失败

```
ReferenceError (500): useMarkdown is not defined
```

**原因**：Nuxt 的自动导入只识别 `use` 开头的**函数**。
我写的是 `composables/useMarkdown.ts` 导出 `renderMarkdown()` 和 `extractExcerpt()`，
不叫 `useMarkdown()`，所以不会被自动导入。

**解决**：显式导入，更清晰。

```ts
import { renderMarkdown } from '~/composables/useMarkdown'
```

**教训**：Nuxt 的约定是「composable 文件导出 `useXxx()` 函数」。
如果导出的是普通工具函数，就老老实实写 import，别指望自动导入。

### M1 实现要点

**后端**：

- `Article` 实体 + `slug` 唯一索引
- `ArticleRequest` / `ArticleResponse` 分离（避免批量赋值、控制暴露字段）
- `ArticleService` 承载业务逻辑（slug 规范化、冲突校验、阅读量自增）
- `GlobalExceptionHandler` 统一错误格式
- `SeedData` 插入 4 篇示例文章（用 slug 判断，重启不重复）

**前端**：

- `useArticles.ts` 统一 API 封装
- `useMarkdown.ts` 封装 marked
- `types/article.ts` 前后端共享类型
- 首页：列表 + 搜索 + 标签筛选 + 分页
- 详情页：Markdown 渲染
- 写文章页：表单 + 实时预览
- 404 页

**验证结果**：

| 测试 | 结果 |
|---|---|
| 列表 | ✅ 4 篇，按发布时间倒序 |
| 搜索 `keyword=java` | ✅ 1 篇 |
| 标签筛选 `tag=nuxt` | ✅ 1 篇 |
| 详情 + 阅读量 | ✅ viewCount 递增 |
| 创建文章 | ✅ 201 |
| 重复 slug | ✅ 409 |
| 缺标题 | ✅ 400 + 字段级错误 |
| 删除文章 | ✅ 204 |
| 404 页面 | ✅ |
| Markdown 渲染 | ✅ 表格、代码块、任务列表都正常 |

---

## 2026-12-29 — M1 打磨：阅读体验增强

在 M1 跑通之后做了一轮打磨，重点是**阅读体验**。

### 新增功能

| 功能 | 实现 |
|---|---|
| 阅读进度条 | `useReadingProgress.ts`，rAF 节流，固定页面顶部 |
| 文章目录（TOC） | `extractToc()` 从 Markdown 提取 h2/h3，长文（≥3 个标题）才显示 |
| 阅读时长 | `estimateReadMinutes()`，中文 400 字/分 + 英文 200 词/分 |
| 上一篇/下一篇 | 后端 `/neighbors` 端点 + 前端 lazy 加载 |
| 暗色/亮色主题 | `useTheme.ts`，CSS 变量切换，localStorage 持久化 |
| 草稿自动保存 | 每 3 秒存 localStorage，刷新不丢 |
| SEO meta | 文章页 title/description/og:* |

### 坑：package-private record 跨类不可见

```java
// ArticleController.java 里
record NeighborResponse(ArticleResponse prev, ArticleResponse next) {}

// ArticleService.java 里引用 → 编译错误
public ArticleController.NeighborResponse getNeighbors(...)  // ✗ 找不到符号
```

**原因**：Java 的 package-private（无修饰符）只在**同包同编译单元**内可见。
嵌套在 Controller 里的 record，Service 虽然同包，但作为**嵌套类型**需要通过
`Outer.Inner` 引用，而编译器对 package-private 嵌套类型的跨文件访问处理不一致。

**解决**：单独开一个文件 `NeighborResponse.java`，public record。

**教训**：跨层共享的 DTO 不要嵌套在某一层里，单独成文件。嵌套类型会让
依赖方向变模糊（Service 依赖 Controller 是反的）。

### TOC 锚点：marked 默认不生成 id

`marked` 出于 XSS 防护，默认不给标题加 `id`。所以目录点击跳不过去。

**解决**：客户端 `onMounted` 后手动给 `h2/h3` 加 id，
用 `extractToc` 生成的 id 做映射（同名标题加序号去重）。

**为什么不在 SSR 阶段做**：SSR 和客户端的 DOM 必须一致，否则 hydration 报错。

### 主题切换的 hydration 坑

`localStorage` 在 SSR 期间不可访问。如果 `useTheme` 在 setup 阶段就读，
服务端渲染的是默认主题，客户端读到的是用户偏好，两边不一致 → hydration mismatch。

**解决**：setup 阶段只设默认值，`onMounted` 里再读 localStorage 并应用。
代价是首帧会闪一下默认主题 —— 对博客可接受。

---

## 待记录

- M2 用户系统
- M3 评论
- M4 搜索
- M5 多端
- M6 部署
