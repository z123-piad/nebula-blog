package com.nebula.blog.article;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * 种子数据。
 *
 * <p>首次启动时插入几篇示例文章，这样前端页面不会是空的。
 * 已有数据时跳过（用 slug 判断），保证重启不会重复插入。
 *
 * @author nebula
 */
@Component
public class SeedData implements CommandLineRunner {

    private final ArticleRepository repository;

    public SeedData(ArticleRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (repository.count() > 0) {
            return; // 已有数据，跳过
        }

        save("hello-nebula-blog",
                "你好，Nebula Blog",
                "这是这个博客的第一篇文章。它不是用现成的博客系统搭的，而是从零开始写的。",
                """
                ## 为什么不用 WordPress

                因为这个博客的目的不是「有一个博客」，而是**练习最新的技术架构**。

                用 WordPress 五分钟就能上线，但你学不到任何东西。

                ## 技术栈

                | 层 | 选型 |
                |---|---|
                | 后端 | Spring Boot 3.5.3 + Java 25 |
                | Web | Nuxt 4 + Vue 3 |
                | 桌面 | Tauri 2 |
                | 移动 | PWA / Capacitor |

                ## 接下来

                - [x] 后端骨架
                - [x] 前端骨架
                - [ ] 文章 CRUD
                - [ ] 用户系统
                - [ ] 搜索
                """,
                "nuxt,spring-boot,架构",
                14);

        save("java-25-what-is-new",
                "Java 25 有什么新东西",
                "Java 25 是最新的 LTS 版本。这篇记录一下我在升级过程中实际用到的变化。",
                """
                ## 简单值对象（Flexible Constructor Bodies）

                Java 25 里，构造器可以在调用 `super()` 之前做参数校验了。

                ```java
                public record Point(int x, int y) {
                    public Point {
                        if (x < 0 || y < 0) {
                            throw new IllegalArgumentException("坐标不能为负");
                        }
                    }
                }
                ```

                这在以前是不允许的 —— 必须先 `super()` 才能用 `this`。

                ## 未命名变量

                `_` 现在是保留标识符，用来明确表示「这个值我不关心」：

                ```java
                try (var _ = acquireResource()) { ... }
                ```

                ## 对这个项目的意义

                我们用 Java 25 跑 Spring Boot 3.5.3，编译和运行都正常。
                实际上这次升级最痛的不是语言特性，而是生态兼容性 ——
                好在 Spring Boot 3.5.x 已经完全支持了。
                """,
                "java,jdk,新特性",
                10);

        save("why-modular-monolith",
                "为什么先做模块化单体，不做微服务",
                "2 核 2G 的服务器跑微服务是自讨苦吃。模块化单体是更现实的起点。",
                """
                ## 微服务的隐性成本

                - 服务间调用的网络延迟和序列化开销
                - 分布式事务（要么上 Saga，要么接受最终一致）
                - 每个服务独立部署、独立监控、独立日志聚合
                - 本地开发要同时起一堆进程

                这些成本在团队只有一个人的时候，是纯负债。

                ## 模块化单体

                Spring Modulith 的思路：**物理上是一个进程，逻辑上是多个模块**。

                ```
                com.nebula.blog
                ├── article   文章
                ├── user      用户
                ├── comment   评论
                └── search    搜索
                ```

                模块之间通过事件通信，不直接引用对方的 Repository。
                这样将来真要拆成微服务，边界已经划好了。

                ## 什么时候该拆

                当某个模块的团队规模、发布节奏或资源需求
                **明显异于**其他模块时，再拆。

                在那之前，拆只是增加了运维负担。
                """,
                "架构,spring-modulith,微服务",
                8);

        save("spring-boot-35-running-notes",
                "Spring Boot 3.5 升级笔记",
                "从 3.2 升到 3.5 的过程中踩到的坑，记下来给以后的自己看。",
                """
                ## 1. 关键配置变更

                `spring.jpa.open-in-view` 在新版本里默认仍然是 true，
                但官方建议显式关掉。关掉之后如果有 N+1 查询会立刻暴露，
                这是好事。

                ```yaml
                spring:
                  jpa:
                    open-in-view: false
                ```

                ## 2. 端口冲突

                这台机器上 8080 被 SeaWeedFS 占了，后端改到 8088。
                记录一下，免得下次又忘了。

                ## 3. H2 内存库够不够用

                本地开发完全够。生产换 MySQL 时只需要改
                `application-prod.yml` 里的 datasource 配置，
                因为我们没用任何 H2 特有的语法。

                ## 4. Java 25 兼容性

                `maven-compiler-plugin` 需要 3.13+ 才能正确识别
                `release = 25`。用 Spring Boot 的 parent 就自动带上了。
                """,
                "spring-boot,升级,java",
                6);

        System.out.println("[SeedData] 已插入 4 篇示例文章");
    }

    private void save(String slug, String title, String summary,
                      String content, String tags, int daysAgo) {
        Article a = new Article();
        a.setSlug(slug);
        a.setTitle(title);
        a.setSummary(summary);
        a.setContent(content);
        a.setTags(tags);
        a.setStatus(Article.Status.PUBLISHED);
        a.setViewCount(0L);
        a.setCreatedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        a.setUpdatedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        a.setPublishedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        repository.save(a);
    }
}
