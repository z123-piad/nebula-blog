# nebula-blog

个人博客项目 —— 统一后端 + Web / 移动端 / 桌面端。

**目标**：不是做一个博客，而是借博客练最新技术架构。

## 技术栈

| 层 | 选型 | 版本 |
|---|---|---|
| 后端 | Spring Boot + Java | 3.5.3 / 25 LTS |
| Web 前端 | Nuxt + Vue | 4.x / 3.x |
| 桌面端 | Tauri | 2.x |
| 移动端 | PWA 优先，Capacitor 兜底 | — |
| 数据库 | MySQL（本地开发 H2） | 8.x |

## 目录结构

```
nebula-blog/
├── apps/
│   ├── server/     # Spring Boot 统一后端
│   ├── web/        # Nuxt Web 端
│   ├── mobile/     # 移动端
│   └── desktop/    # Tauri 桌面端
├── packages/       # 共享代码
├── infra/          # 部署与文档
└── scripts/        # 构建脚本
```

## 快速开始

### 后端

```bash
cd apps/server
mvn spring-boot:run
```

服务启动在 http://localhost:8080，健康检查 http://localhost:8080/actuator/health。

### 数据库（本地开发）

当前使用 H2 内存数据库，无需安装。生产环境切换 MySQL。

## 里程碑

- [x] M0 - 链路打通（仓库 → 后端 → 前端 → Docker → 推送）
- [ ] M1 - 博客核心（文章 CRUD + 列表 + 详情页）
- [ ] M2 - 用户系统（登录 + 权限）
- [ ] M3 - 评论与标签
- [ ] M4 - 搜索
- [ ] M5 - 多端适配
