# nebula-blog

个人博客项目 —— 统一后端 + Web / 移动端 / 桌面端。

**目标不是做一个博客，而是借博客练习最新的技术架构。**

用 WordPress 五分钟就能上线，但学不到任何东西。这里的所有代码都是自己写的。

---

## 快速开始

### 环境要求

| 工具 | 版本 | 说明 |
|---|---|---|
| JDK | 25（最新 LTS） | `sudo apt install openjdk-25-jdk` |
| Maven | 3.8+ | `sudo apt install maven` |
| Node.js | 20+ | 推荐 24，用 nvm 管理 |

### 1. 启动后端

```bash
cd apps/server
mvn spring-boot:run
```

后端跑在 **http://localhost:8088**

> ⚠️ 端口是 8088 不是 8080 —— 这台机器上 8080 被 SeaWeedFS 占了。

验证：

```bash
curl http://127.0.0.1:19091/actuator/health
# {"status":"UP"}
```

### 2. 启动前端

```bash
cd apps/web
npm install
npm run dev
```

前端跑在 **http://localhost:3000**

打开 http://localhost:3000 ，首页应该能看到 4 篇示例文章。

### 3. 体验功能

- **首页** — 文章列表、关键词搜索、标签筛选、分页
- **文章详情** — Markdown 渲染，自动 +1 阅读量
- **写文章** — 表单 + 实时 Markdown 预览，可存草稿或直接发布
- **关于** — 技术栈与设计原则说明

---

## 项目结构

```
nebula-blog/
├── apps/
│   ├── server/          # Spring Boot 统一后端
│   │   └── src/main/java/com/nebula/blog/
│   │       ├── NebulaBlogApplication.java   # 启动类
│   │       ├── article/                     # 文章模块
│   │       │   ├── Article.java             # 实体
│   │       │   ├── ArticleRepository.java   # 数据访问
│   │       │   ├── ArticleService.java      # 业务逻辑
│   │       │   ├── ArticleController.java   # REST 接口
│   │       │   ├── ArticleRequest.java      # 请求 DTO
│   │       │   ├── ArticleResponse.java     # 响应 DTO
│   │       │   └── SeedData.java            # 种子数据
│   │       └── common/
│   │           └── GlobalExceptionHandler.java  # 统一异常处理
│   │
│   ├── web/             # Nuxt 4 Web 端
│   │   ├── app.vue
│   │   ├── layouts/default.vue     # 全局布局（导航 + 页脚）
│   │   ├── pages/
│   │   │   ├── index.vue           # 首页：列表 + 搜索 + 标签
│   │   │   ├── about.vue           # 关于页
│   │   │   ├── write.vue           # 写文章
│   │   │   ├── article/[slug].vue  # 文章详情
│   │   │   └── [...slug].vue       # 404
│   │   ├── composables/
│   │   │   ├── useArticles.ts      # 文章 API 封装
│   │   │   └── useMarkdown.ts      # Markdown 渲染
│   │   ├── types/article.ts        # 前后端共享类型
│   │   └── assets/css/main.css     # 全局样式
│   │
│   ├── mobile/          # 移动端（规划中）
│   └── desktop/         # 桌面端 Tauri（规划中）
│
├── packages/            # 共享代码（规划中）
├── infra/               # 部署配置与文档
└── scripts/             # 构建脚本
```

---

## API 文档

所有接口都在 `/api` 下，返回 JSON。

### 文章

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/articles` | 分页列表（仅已发布） |
| GET | `/api/articles/{slug}` | 详情（自动 +1 阅读量） |
| POST | `/api/articles` | 创建文章 |
| PUT | `/api/articles/{slug}` | 更新文章 |
| DELETE | `/api/articles/{slug}` | 删除文章 |
| GET | `/api/tags` | 所有标签 |

### 列表查询参数

| 参数 | 默认 | 说明 |
|---|---|---|
| `page` | 0 | 页码，从 0 开始 |
| `size` | 10 | 每页条数，上限 50 |
| `keyword` | - | 关键词，匹配标题或摘要 |
| `tag` | - | 标签筛选 |

示例：

```bash
# 搜索含 "java" 的文章
curl "http://localhost:8088/api/articles?keyword=java"

# 只看 nuxt 标签，第 2 页，每页 5 条
curl "http://localhost:8088/api/articles?tag=nuxt&page=1&size=5"
```

### 创建文章

```bash
curl -X POST http://localhost:8088/api/articles \
  -H "Content-Type: application/json" \
  -d '{
    "slug": "my-first-post",
    "title": "我的第一篇文章",
    "summary": "摘要",
    "content": "## 标题\n\n正文内容",
    "tags": "java,随笔",
    "status": "PUBLISHED"
  }'
```

**状态码**：`201` 创建成功 · `400` 参数校验失败 · `409` slug 已存在

### 错误响应格式

```json
{
  "timestamp": "2026-12-29T19:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "参数校验失败",
  "details": { "title": "标题不能为空" }
}
```

---

## 设计决策

### 为什么是模块化单体，不是微服务

2 核 2G 的服务器跑微服务是自讨苦吃。服务间调用的网络开销、分布式事务、
每个服务独立部署监控 —— 这些成本在单人项目里是纯负债。

Spring Modulith 的思路：**物理上一个进程，逻辑上多个模块**。
模块之间通过事件通信，不直接引用对方的 Repository。
将来真要拆，边界已经划好了。

### 为什么 DTO 和实体分离

实体是数据库的形状，DTO 是 API 的契约。混用的话：
- 实体加个字段就自动暴露给前端（可能泄露敏感数据）
- 客户端可以批量赋值 id、viewCount 等不该由它决定的字段
- 校验规则和持久化模型耦合

### 为什么 slug 而不是 ID 做地址

`/article/42` 和 `/article/hello-spring-boot-3`，后者对 SEO 和用户都更友好。
slug 需要规范化（小写、去非法字符），这个逻辑在 `ArticleRequest.normalizeSlug()`。

### 为什么不引入 UI 框架

这个项目的目标是练架构，不是练组件库。手写 CSS 更能理解布局原理，
也避免了为了一个博客引入几 MB 的依赖。

---

## 开发状态

- [x] M0 — 链路打通（仓库 → 后端 → 前端 → 推送）
- [x] M1 — 博客核心（文章 CRUD + 列表 + 详情 + 搜索 + 标签）
- [ ] M2 — 用户系统（登录 + 权限 + 后台管理）
- [ ] M3 — 评论与标签体系
- [ ] M4 — 全文搜索（Elasticsearch / pgvector）
- [ ] M5 — 多端适配（Tauri 桌面端、PWA 移动端）
- [ ] M6 — 部署上线（Docker + 云服务器 + 域名）

---

## 相关文档

- `infra/docs/architecture.md` — 架构设计详解
- `infra/docs/api.md` — API 完整参考
- `infra/docs/dev-log.md` — 开发日志（踩坑记录）
