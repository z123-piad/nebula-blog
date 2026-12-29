# API 参考

Base URL: `http://localhost:8088`

所有接口返回 `application/json`。错误统一走 `GlobalExceptionHandler`。

---

## 文章

### GET /api/articles

分页查询已发布的文章。

**查询参数**

| 参数 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `page` | int | 0 | 页码，从 0 开始。负数按 0 处理 |
| `size` | int | 10 | 每页条数。1–50，超出自动截断 |
| `keyword` | string | - | 关键词，模糊匹配标题或摘要，不区分大小写 |
| `tag` | string | - | 标签，模糊匹配，不区分大小写 |

**响应**：Spring Data 的 `Page` 结构

```json
{
  "content": [
    {
      "id": 1,
      "slug": "hello-nebula-blog",
      "title": "你好，Nebula Blog",
      "summary": "这是这个博客的第一篇文章...",
      "tags": ["nuxt", "spring-boot", "架构"],
      "status": "PUBLISHED",
      "viewCount": 2,
      "createdAt": "2026-12-15T10:50:00Z",
      "updatedAt": "2026-12-15T10:50:00Z",
      "publishedAt": "2026-12-15T10:50:00Z"
    }
  ],
  "totalElements": 4,
  "totalPages": 1,
  "number": 0,
  "size": 10,
  "first": true,
  "last": true
}
```

> 列表响应的 `content` 字段为 `null`（不返回正文），减少传输体积。

**示例**

```bash
# 第一页，每页 5 条
curl "http://localhost:8088/api/articles?size=5"

# 搜索
curl "http://localhost:8088/api/articles?keyword=spring"

# 标签筛选 + 翻页
curl "http://localhost:8088/api/articles?tag=java&page=1&size=5"
```

---

### GET /api/articles/{slug}

获取文章详情，**访问即阅读量 +1**。

**路径参数**

| 参数 | 说明 |
|---|---|
| `slug` | 文章的 URL 标识 |

**响应**：完整文章，`content` 字段为 Markdown 原文

```json
{
  "id": 1,
  "slug": "hello-nebula-blog",
  "title": "你好，Nebula Blog",
  "summary": "...",
  "content": "## 为什么不用 WordPress\n\n...",
  "tags": ["nuxt", "spring-boot"],
  "status": "PUBLISHED",
  "viewCount": 3,
  "createdAt": "2026-12-15T10:50:00Z",
  "updatedAt": "2026-12-15T10:50:00Z",
  "publishedAt": "2026-12-15T10:50:00Z"
}
```

**错误**

| 状态码 | 情况 |
|---|---|
| 404 | slug 不存在，或文章是草稿 |

```json
{
  "timestamp": "2026-12-29T19:00:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "文章不存在: not-exist"
}
```

---

### GET /api/articles/{slug}/neighbors

获取当前文章的上一篇 / 下一篇。

按发布时间排序：`prev` 是时间更早的那篇，`next` 是时间更晚的那篇。
首页列表也是倒序，保持一致。

**响应**

```json
{
  "prev": { "slug": "...", "title": "...", ... },
  "next": { "slug": "...", "title": "...", ... }
}
```

没有相邻文章时对应字段为 `null`。

**示例**

```bash
curl "http://localhost:8088/api/articles/java-25-what-is-new/neighbors"
```

> 前端用 lazy 加载调这个接口，失败不影响详情页主流程。

---

### POST /api/articles

创建文章。

**请求体**

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `slug` | string | ✅ | URL 标识。会被规范化（转小写、去非法字符、空格转连字符） |
| `title` | string | ✅ | 标题，最长 200 |
| `summary` | string | ❌ | 摘要，最长 500 |
| `content` | string | ✅ | Markdown 正文 |
| `tags` | string | ❌ | 逗号分隔，如 `"java,spring"`，最长 300 |
| `status` | string | ❌ | `DRAFT` 或 `PUBLISHED`，默认 `DRAFT` |

**示例**

```bash
curl -X POST http://localhost:8088/api/articles \
  -H "Content-Type: application/json" \
  -d '{
    "slug": "My First Post",
    "title": "我的第一篇文章",
    "summary": "摘要内容",
    "content": "## 标题\n\n正文 **加粗**",
    "tags": "java,随笔",
    "status": "PUBLISHED"
  }'
```

> 注意 slug 传的是 `"My First Post"`（大写带空格），
> 服务端会规范化成 `my-first-post`。

**响应**：`201 Created`，body 是完整的 `ArticleResponse`

**错误**

| 状态码 | 情况 |
|---|---|
| 400 | 参数校验失败（缺必填字段、超长） |
| 409 | slug 已存在 |

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "参数校验失败",
  "details": { "title": "标题不能为空" }
}
```

---

### PUT /api/articles/{slug}

更新文章。**只能改内容类字段**，`id`、`viewCount`、`createdAt` 不可改。

**请求体**：同 `POST`，字段全部必填（除 `summary`、`tags`、`status`）

**行为说明**

- 如果 `slug` 变了，会校验新 slug 是否被占用（占用则 409）
- 如果 `status` 从 `DRAFT` 改成 `PUBLISHED`，自动补上 `publishedAt`
- `viewCount` 不受影响

**响应**：`200 OK`

**错误**：`404`（slug 不存在）、`400`（校验失败）、`409`（新 slug 冲突）

---

### DELETE /api/articles/{slug}

删除文章。

**响应**：`204 No Content`（无 body）

**错误**：`404`（slug 不存在）

---

## 标签

### GET /api/tags

获取所有已发布文章的标签，去重、排序。

**响应**

```json
["java", "jdk", "nuxt", "spring-boot", "spring-modulith", "升级", "微服务", "新特性", "架构"]
```

---

## 健康检查

### GET /actuator/health

Spring Boot Actuator 提供，用于服务探活。

```json
{ "status": "UP" }
```

其他可用端点：`/actuator/info`、`/actuator/metrics`

---

## 通用说明

### 时间格式

所有时间字段是 ISO-8601 UTC 格式：`2026-12-15T10:50:00Z`。
前端用 `new Date(iso)` 解析，格式化成 `YYYY/MM/DD`。

### 分页参数越界处理

- `page < 0` → 按 0 处理
- `size < 1` → 按 1 处理
- `size > 50` → 截断为 50

这样做是为了防止恶意请求一次性拉全部数据。

### 认证

**当前所有接口都是开放的**，包括写操作。M2 会加登录和权限。

⚠️ 在部署到公网之前必须完成 M2，否则任何人都能删你的文章。

### 错误响应统一格式

```json
{
  "timestamp": "ISO-8601 时间",
  "status": "HTTP 状态码",
  "error": "状态码描述",
  "message": "人可读的错误信息",
  "details": { "字段名": "具体错误" }   // 仅参数校验失败时有
}
```

前端只需要写一套错误处理，不用为每种错误单独适配。
