# 架构设计

本文记录 nebula-blog 的架构决策和理由。**每个决策都写了「为什么不选另一个」**，
因为架构文档只写结论的话，半年后没人知道为什么这么选。

---

## 1. 整体形态：模块化单体

### 决策

物理上是一个 Spring Boot 进程，逻辑上按业务切成多个模块。

```
com.nebula.blog
├── article    文章（当前唯一实现的模块）
├── user       用户（M2）
├── comment    评论（M3）
└── search     搜索（M4）
```

### 为什么不选微服务

| 考量 | 微服务 | 模块化单体 |
|---|---|---|
| 本地开发 | 要同时起 N 个进程 | 一个进程 |
| 服务间调用 | 网络 + 序列化开销 | 本地方法调用 |
| 事务 | 分布式事务 / Saga | 普通 ACID |
| 部署 | 每个服务独立 CI/CD | 一次构建 |
| 团队规模 | 需要多个小团队 | 1 人也够 |

关键点：**微服务的收益来自「独立团队独立发布」**。一个人的项目拿不到这个收益，
却要付出全部成本。

### 模块间通信规则

当前阶段模块间可以直接调用（因为只有一个模块）。
M2 引入第二个模块时，会加上这两条约束：

1. **不允许跨模块访问 Repository** —— 只能通过对方的 Service 或事件
2. **模块间用领域事件解耦** —— `ArticlePublishedEvent` 而不是直接调 `UserService`

这样将来拆微服务，把事件总线换成消息队列就行，业务代码不用改。

---

## 2. 数据层

### 实体与 DTO 分离

```
Article (entity)          ← 数据库的形状，含 id/viewCount/createdAt
   ↓ 转换
ArticleResponse (record)  ← API 的契约，字段由我们显式决定
```

**为什么**：如果 Controller 直接返回实体，实体加个 `passwordHash` 字段
就自动暴露给前端了。分离之后，暴露什么字段是明确写出来的。

**代价**：多一层转换代码。值不值？对于博客这种小项目，其实可以偷懒。
但既然目的是练架构，就按规范来 —— 而且这个转换逻辑很短（`ArticleResponse.summaryOf()`）。

### 分页用 Spring Data 的 Page

```java
Page<Article> page = repository.searchPublished(keyword, tag, pageable);
return page.map(ArticleResponse::summaryOf);
```

`Page` 自带 `totalElements`、`totalPages`、`first`、`last`，
前端分页组件直接用，不用自己算。

### 查询用 JPQL 而不是方法名派生

```java
// 方法名派生：关键词 + 标签组合，方法名会长得没法看
List<Article> findByTitleContainingIgnoreCaseAndTagsContainingIgnoreCase(...)

// JPQL：意图清晰
@Query("SELECT a FROM Article a WHERE ...")
```

当查询条件超过两个，方法名派生就不可读了。

### H2 → MySQL 的迁移策略

本地开发用 H2 内存库（零配置），生产用 MySQL。

**关键约束：不用任何 H2 特有语法。**

`ddl-auto: update` 会让 Hibernate 自动生成表结构，两边行为一致。
如果哪天要用 MySQL 特有的功能（全文索引、JSON 字段），
就在 SQL 里加方言判断，而不是改实体。

---

## 3. 接口层

### REST 约定

```
GET    /api/articles          列表（分页）
GET    /api/articles/{slug}   详情
POST   /api/articles          创建
PUT    /api/articles/{slug}   更新
DELETE /api/articles/{slug}   删除
GET    /api/tags              标签
```

**用 slug 而不是 id**：`/article/hello-spring-boot-3` 比 `/article/42`
对 SEO 和用户都友好。代价是 slug 要做规范化和冲突校验。

### 统一错误格式

```json
{
  "timestamp": "...",
  "status": 400,
  "error": "Bad Request",
  "message": "参数校验失败",
  "details": { "title": "标题不能为空" }
}
```

**为什么不用 Spring 默认的错误格式**：默认的 Whitelabel 错误页是 HTML，
API 消费方拿到 HTML 没法解析。统一格式之后，前端只需要写一套错误处理。

**为什么故意不返回堆栈**：生产环境把堆栈给客户端等于泄露内部结构
（类名、路径、依赖版本）。真出问题看服务端日志。

### 业务异常 vs 技术异常

```java
// 业务异常 —— 映射到具体的 HTTP 状态码
throw new ArticleNotFoundException(slug);  // → 404
throw new SlugConflictException(slug);     // → 409

// 技术异常 —— 不该发生，发生了就是 bug
throw new NullPointerException(...);       // → 500
```

用专门的异常类而不是 `RuntimeException` + 字符串判断，
这样全局异常处理器可以用 `@ExceptionHandler(具体类.class)` 精确匹配。

---

## 4. 前端

### Nuxt 的数据获取策略

```ts
const { data, pending, error } = await useFetch('/api/articles', {
  key: () => `articles-${page}-${keyword}-${tag}`,  // 关键：key 要包含所有参数
  baseURL: apiBase,
  query: computed(() => ({ page, size, keyword, tag }))
})
```

**`key` 必须包含所有影响结果的参数**，否则切换筛选条件时 Nuxt 会复用旧数据，
页面看起来「点了没反应」。这是 Nuxt 最容易踩的坑之一。

### Markdown 渲染

用 `marked` 而不是自己写解析器。自己写的 Markdown 解析器有无穷无尽的边界情况。

**安全说明**：当前不做 HTML 转义，因为内容是作者本人在后台写的，不是用户评论。
如果 M3 开放评论，必须加 sanitize（DOMPurify 或类似）。

### 为什么不用 UI 框架

目标是练架构，不是练组件库。手写 CSS 更能理解布局原理，
也避免为一个博客引入几 MB 依赖。

样式用 CSS 自定义属性（`:root` 里的变量）做主题，将来加浅色主题只改变量。

---

## 5. 可观测性（规划中）

M6 之前会加：

- **Spring Boot Actuator** — 已有，`/actuator/health`、`/actuator/metrics`
- **OpenTelemetry** — 分布式追踪，前后端串联
- **结构化日志** — JSON 格式，方便 grep 和日志平台采集

**为什么现在就规划**：出问题能查，比什么都重要。
博客项目虽然小，但「部署到云服务器后打不开」这种问题，
没有可观测性会查到怀疑人生。

---

## 6. 技术栈版本

| 组件 | 版本 | 选择理由 |
|---|---|---|
| Java | 25 | 最新 LTS，用户要求 |
| Spring Boot | 3.5.3 | Maven Central 最新稳定版（无 4.x） |
| Nuxt | 4.7.1 | 最新大版本 |
| Vue | 3.5.48 | 当前稳定版 |
| TypeScript | 5.9.3 | Nuxt 4 兼容的稳定版 |
| marked | 18.4.5 | 最新 |

**原则：不为「新」牺牲可用。** 如果某个新版本和生态不兼容，回退到上一个稳定版。
这次唯一有风险的是 TypeScript 7（编译器重写），实测后决定不用，留在 5.x。
