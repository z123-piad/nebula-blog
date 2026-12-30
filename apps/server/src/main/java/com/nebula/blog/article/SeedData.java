package com.nebula.blog.article;

import com.nebula.blog.article.ArticleRepository;
import com.nebula.blog.auth.PasswordHasher;
import com.nebula.blog.category.Category;
import com.nebula.blog.category.CategoryRepository;
import com.nebula.blog.friendlink.FriendLink;
import com.nebula.blog.friendlink.FriendLinkRepository;
import com.nebula.blog.user.User;
import com.nebula.blog.user.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * 种子数据。
 *
 * <p>首次启动时插入测试账号和几篇示例文章，这样前端页面不会是空的。
 * 已有数据时跳过，保证重启不会重复插入。
 *
 * <h3>为什么要造用户</h3>
 *
 * <p>H2 是内存库，每次重启数据清空。而示例文章需要真实作者
 * （{@code authorId} 非 null），才能测「文章作者删自己文章下的评论」
 * 这条权限路径 —— M2 之前的文章全是无主的，测不到。
 *
 * <h3>为什么第一个注册的用户是管理员</h3>
 *
 * <p>真实部署时第一个用户由管理员自己注册（{@code AuthService} 里
 * {@code count()==0} 就设 ADMIN）。这里种一个 admin 只是本地开发方便。
 *
 * @author nebula
 */
@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="nebula.seed", havingValue="true", matchIfMissing=true)
public class SeedData implements CommandLineRunner {

    private final ArticleRepository repository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final FriendLinkRepository friendLinkRepository;

    /** 种子分类 id（slug → id），文章挂分类用 */
    private final java.util.Map<String, Long> catIds = new java.util.HashMap<>();

    public SeedData(ArticleRepository repository, UserRepository userRepository,
                    CategoryRepository categoryRepository,
                    FriendLinkRepository friendLinkRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.friendLinkRepository = friendLinkRepository;
    }

    @Override
    public void run(String... args) {
        seedUsers();
        seedCategories();
        seedFriendLinks();

        if (repository.count() > 0) {
            return; // 已有数据，跳过
        }

        saveWithAuthor(adminId,
                "hello-nebula-blog",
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
                14,
                "tech");

        saveWithAuthor(aliceId,
                "java-25-what-is-new",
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
                10,
                "tech");

        saveWithAuthor(null,
                "why-modular-monolith",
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
                8,
                "arch");

        saveWithAuthor(bobId,
                "spring-boot-35-running-notes",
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
                6,
                "tech");

        System.out.println("[SeedData] 已插入 4 篇示例文章");
    }

    /**
     * 种子分类。已存在则跳过（拿 slug 查），不存在则建。
     *
     * <p>分类是站点结构，不像文章那样「重启就没了」——
     * 但 H2 是内存库，所以每次启动都得重建。
     */
    private void seedCategories() {
        seedCat("tech", "技术", "编程语言、框架与工程实践", 1);
        seedCat("arch", "架构", "系统设计与技术选型", 2);
        seedCat("life", "生活随笔", "非技术的碎碎念", 3);
        seedCat("java", "Java 生态", "JDK、Spring 与 JVM 相关", 4);
        System.out.println("[SeedData] 已插入 4 个分类");
    }

    private void seedCat(String slug, String name, String desc, int sort) {
        Long id = categoryRepository.findBySlug(slug)
                .map(Category::getId)
                .orElseGet(() -> categoryRepository
                        .save(new Category(slug, name, desc, sort))
                        .getId());
        catIds.put(slug, id);
    }

    /**
     * 种子友链。
     *
     * <p>分两组：技术圈（ACTIVE，前台展示）和待审核（PENDING，
     * 测后台审核流程）。已存在则跳过。
     */
    private void seedFriendLinks() {
        if (friendLinkRepository.count() > 0) {
            return;
        }
        seedLink("阮一峰的网络日志", "https://www.ruanyifeng.com/",
                "科技爱好者周刊", "技术圈", 1, FriendLink.Status.ACTIVE);
        seedLink("美团技术团队", "https://tech.meituan.com/",
                "美团技术团队博客", "技术圈", 2, FriendLink.Status.ACTIVE);
        seedLink("阿里云开发者社区", "https://developer.aliyun.com/",
                "开发者社区", "技术圈", 3, FriendLink.Status.ACTIVE);
        seedLink("某个还没上线的博客", "https://example.com/",
                "朋友的博客，申请友链中", "朋友们", 4, FriendLink.Status.PENDING);
        System.out.println("[SeedData] 已插入 4 个友链");
    }

    private void seedLink(String name, String url, String desc,
                          String group, int sort, FriendLink.Status status) {
        friendLinkRepository.save(new FriendLink(name, url, desc, group, sort, status));
    }

    /** 种子用户 id，示例文章的作者用 */
    private Long adminId;
    private Long aliceId;
    private Long bobId;

    /**
     * 造三个测试账号（H2 内存库每次重启都要重造）。
     *
     * <p>密码走 BCrypt 和生产一致 —— 不因为是种子数据就存明文，
     * 免得哪天拿这段代码去生产。
     */
    private void seedUsers() {
        if (userRepository.count() > 0) {
            // 已有用户（比如手动注册过），把 id 找出来给文章用
            userRepository.findByUsername("admin").ifPresent(u -> adminId = u.getId());
            userRepository.findByUsername("alice").ifPresent(u -> aliceId = u.getId());
            userRepository.findByUsername("bob").ifPresent(u -> bobId = u.getId());
            return;
        }

        PasswordHasher hasher = new PasswordHasher();

        User admin = new User("admin", hasher.hash("Admin123456"), "站长");
        admin.setRole(User.Role.ADMIN);
        User alice = new User("alice", hasher.hash("Alice123456"), "爱丽丝");
        User bob = new User("bob", hasher.hash("Bob123456"), "鲍勃");

        adminId = userRepository.save(admin).getId();
        aliceId = userRepository.save(alice).getId();
        bobId = userRepository.save(bob).getId();

        System.out.println("[SeedData] 已插入 3 个测试账号 "
                + "(admin/Admin123456, alice/Alice123456, bob/Bob123456)");
    }

    /** 无作者的示例文章（authorId 为 null，测「无主文章」路径） */
    private void save(String slug, String title, String summary,
                      String content, String tags, int daysAgo) {
        saveWithAuthor(null, slug, title, summary, content, tags, daysAgo, null);
    }

    /** 指定作者的示例文章 */
    private void saveWithAuthor(Long authorId, String slug, String title,
                                String summary, String content, String tags,
                                int daysAgo) {
        saveWithAuthor(authorId, slug, title, summary, content, tags, daysAgo, null);
    }

    /** 指定作者和分类的示例文章 */
    private void saveWithAuthor(Long authorId, String slug, String title,
                                String summary, String content, String tags,
                                int daysAgo, String categorySlug) {
        Article a = new Article();
        a.setAuthorId(authorId);
        a.setSlug(slug);
        a.setTitle(title);
        a.setSummary(summary);
        a.setContent(content);
        a.setTags(tags);
        a.setCategoryId(categorySlug == null ? null : catIds.get(categorySlug));
        a.setStatus(Article.Status.PUBLISHED);
        a.setViewCount(0L);
        a.setCreatedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        a.setUpdatedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        a.setPublishedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        repository.save(a);
    }
}
