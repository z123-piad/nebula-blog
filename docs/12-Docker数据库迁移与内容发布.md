# Docker PostgreSQL 迁移与内容发布

## 一、现在的数据存在哪里

自本次切换起，正式环境使用 PostgreSQL 17。第 11 篇中的 H2 文件和在线备份属于切换前的方案。Spring Boot 和 Nuxt 继续由本机用户服务运行，PostgreSQL 由 Docker Compose 管理。专用容器 nebula-blog-db-1 只监听 127.0.0.1 的 15432 端口，业务库名为 nebula，应用使用独立的 nebula_app 账号。原有共享数据库容器不需要调整。

数据保存在命名卷 nebula-blog_pgdata。容器采用 unless-stopped 策略。常规维护使用 docker compose restart db，禁止在保留数据时执行 down -v。媒体文件、访问统计和站点设置继续保存在 ~/.local/share/nebula-blog 中，数据库归档不包含这些文件。

## 二、怎样迁移和校验

1. 在项目根目录执行 infra/postgres/setup.sh。脚本使用本机用户专用配置目录创建容器和应用账号所需的配置文件，配置不进入 Git。正式环境的 API 服务还要读取已有的 api.env。
2. 全新空库需要导入 infra/postgres/schema.sql。在 infra/postgres 下执行 `docker compose exec -T db psql -X -1 -v ON_ERROR_STOP=1 -U nebula_app -d nebula < schema.sql`。已有业务数据库不要重复初始化。Spring 启动时使用 validate 校验表结构。
3. 先在演练库验证，再停写并关闭 H2 后端，复制 site.mv.db 到受限备份目录。运行 `infra/postgres/import.sh /只读副本目录/site nebula`，数据库路径不含 .mv.db。脚本需要本机 Maven 缓存中的 H2 2.3.232 和 PostgreSQL JDBC 42.7.7。
4. 迁移程序在事务中锁定目标表，依次迁移用户、分类、友链、文章和评论。遇到已有业务行会中止。逐字段核验时统一时间表示，保留原始编号，并按 H2 下一编号和现存最大编号修复 PostgreSQL 自增序列。任何校验失败都会回滚业务行。
5. 使用 infra/systemd 中的 nebula-api.service 切换到 postgres 配置。通过 pg_stat_activity 核对应用连接，再验证飞书账号关联、文章、后台编辑和公网接口。原 H2 文件保留作切换时点的冷备。切换后的新写入仅在 PostgreSQL 中，不能直接改回旧库，否则新数据会丢失。

## 三、自动备份与恢复

nebula-pg-backup.timer 每天北京时间 03:15 执行，使用 Persistent=true 补跑停机错过的任务。infra/postgres/backup.sh 使用 pg_dump 自定义格式，先写临时文件，检查归档目录后再改名。~/.local/share/nebula-blog/postgres-backups 中保留最近 14 份，手动执行也会计入保留数量。

手动备份可运行 `systemctl --user start nebula-pg-backup.service`。用 `systemctl --user list-timers nebula-pg-backup.timer` 查看计划。执行 `infra/postgres/check-restore.sh /归档绝对路径.dump` 会创建一次性临时数据库，用 pg_restore 恢复并比对六张表，最后清理临时库。验证时如果线上已发生新写入，差异需要结合备份时间判断。该脚本不会覆盖正式库。

首次正式备份恢复后确认 4 个用户、4 篇文章、4 个分类、4 条友链、0 条评论和 0 个历史版本。飞书关联保留 1 个。历史版本从升级后首次编辑开始产生。备份目前仍在同一台主机，应另外安排异机存储。

## 四、新版编辑和审核流程

管理台进入写文章页面，可以从媒体库选择封面，页面支持标题、引用、列表、行内代码、代码块、链接与图片等 Markdown 工具。选中文字后点击工具按钮可为选区加标记。选择首页置顶后，普通文章列表优先按置顶和发布时间排序。全文搜索仍按相关度排序。

定时发布使用浏览器本地时间，提交时转换成 UTC 时间。定时文章先保持草稿状态，后端每 30 秒检查未删除且已到期的文章，发布后触发搜索索引更新。系统停机时任务顺延到恢复运行。恢复一篇已经到期的定时草稿后，它也会进入下一轮发布检查。

每次保存修改前，服务端保留标题、摘要、正文、标签、分类、封面和置顶信息。编辑页显示最近 30 次历史记录。载入历史版本只替换编辑表单，作者检查并保存后才改动正式文章。不会自动回滚发布状态或定时计划。永久删除文章时同步删除历史版本。

普通读者的新评论及回复默认待审核，管理员评论直接公开。进入评论管理，点击通过或拒绝即可改变展示状态。拒绝主评论时公开页面不显示该讨论串，但记录仍然保留。历史迁移评论默认已通过。
