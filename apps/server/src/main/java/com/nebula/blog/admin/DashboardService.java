package com.nebula.blog.admin;

import com.nebula.blog.admin.DashboardResponse.RecentComment;
import com.nebula.blog.admin.DashboardResponse.TagCount;
import com.nebula.blog.admin.DashboardResponse.TopArticle;
import com.nebula.blog.article.Article;
import com.nebula.blog.article.ArticleRepository;
import com.nebula.blog.comment.Comment;
import com.nebula.blog.comment.CommentRepository;
import com.nebula.blog.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据看板服务。
 *
 * <h3>为什么单独一个 service</h3>
 *
 * <p>统计逻辑要跨 article / comment / user 三个聚合根，
 * 放在任何一边都会造成「article 依赖 comment」这种反向耦合。
 * 单独一层让 Controller 只管 HTTP，service 只管组装，
 * 三个仓储各自保持内聚。
 *
 * <h3>为什么不加缓存</h3>
 *
 * <p>看板是管理后台页面，访问频率极低（管理员自己看），
 * 而且数据量小（几篇文章、几百条评论），每次实时查也就几毫秒。
 * 加缓存反而要处理失效问题，不划算。真到了数据量大的那天再说。
 *
 * @author nebula
 */
@Service
public class DashboardService {

    /** 阅读量排行取前几条 */
    private static final int TOP_ARTICLES = 5;
    /** 最新评论取前几条 */
    private static final int RECENT_COMMENTS = 5;
    /** 标签云最多返回多少个标签 */
    private static final int TAG_CLOUD_LIMIT = 30;
    /** 活跃用户统计的时间窗口（天） */
    private static final int ACTIVE_WINDOW_DAYS = 7;
    /** 评论摘要截断长度（按字符，不是字节） */
    private static final int COMMENT_SUMMARY_LENGTH = 60;

    private final ArticleRepository articleRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;

    public DashboardService(ArticleRepository articleRepository,
                            CommentRepository commentRepository,
                            UserRepository userRepository) {
        this.articleRepository = articleRepository;
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
    }

    /**
     * 汇总全部统计指标。
     *
     * <p>只读方法 —— 统计不该改数据，所以不开写事务。
     * 每个子查询都独立，互不依赖，失败时会抛异常由
     * GlobalExceptionHandler 统一转成 500。
     */
    @Transactional(readOnly = true)
    public DashboardResponse build() {
        long userCount = userRepository.count();
        long articleCount = articleRepository.countByDeletedAtIsNull();
        long publishedCount = articleRepository.countByStatusAndDeletedAtIsNull(Article.Status.PUBLISHED);
        long draftCount = articleCount - publishedCount;
        long commentCount = commentRepository.countActiveComments();
        long viewCount = articleRepository.sumViewCount() == null ? 0L : articleRepository.sumViewCount();

        List<TopArticle> topArticles = loadTopArticles();
        List<RecentComment> recentComments = loadRecentComments();
        List<TagCount> tagCloud = loadTagCloud();

        // 活跃用户：7 天内有评论的用户（精确），
        // 再合并「发过文章的」作为近似 —— 精确的登录日志要加表，先不值当。
        long activeUsers = countActiveUsers();

        return new DashboardResponse(
                userCount, articleCount, publishedCount, draftCount,
                commentCount, viewCount, activeUsers,
                topArticles, recentComments, tagCloud
        );
    }

    /** 阅读量最高的已发布文章 */
    private List<TopArticle> loadTopArticles() {
        List<Article> list = articleRepository.findByStatus(Article.Status.PUBLISHED,
                PageRequest.of(0, TOP_ARTICLES, Sort.by(Sort.Direction.DESC, "viewCount")))
                .getContent();

        List<TopArticle> result = new ArrayList<>();
        for (Article a : list) {
            if (a.getStatus() != Article.Status.PUBLISHED) continue;
            result.add(new TopArticle(
                    a.getSlug(), a.getTitle(), a.getViewCount(), a.getPublishedAt()));
        }
        return result;
    }

    /** 最新的评论（连带所属文章标题，避免前端再查一次） */
    private List<RecentComment> loadRecentComments() {
        List<Comment> list = commentRepository.findActiveComments(
                PageRequest.of(0, RECENT_COMMENTS, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent();

        List<RecentComment> result = new ArrayList<>();
        for (Comment c : list) {
            String slug = "";
            String title = "";
            if (c.getArticleId() != null) {
                var article = articleRepository.findById(c.getArticleId());
                if (article.isPresent()) {
                    slug = article.get().getSlug();
                    title = article.get().getTitle();
                }
            }
            result.add(new RecentComment(
                    c.getId(),
                    c.getAuthorName() == null ? "" : c.getAuthorName(),
                    truncate(c.getContent()),
                    slug, title,
                    c.getCreatedAt()
            ));
        }
        return result;
    }

    /**
     * 标签云。
     *
     * <p>文章的 tags 存的是逗号分隔的字符串（不是关联表），
     * 所以只能内存里拆开计数。数据量小（几百篇）时完全够用；
     * 真到几万篇再改成关联表或 ES 聚合。
     */
    private List<TagCount> loadTagCloud() {
        List<Article> all = articleRepository.findByStatusAndDeletedAtIsNull(Article.Status.PUBLISHED);
        Map<String, Long> counter = new LinkedHashMap<>();

        for (Article a : all) {
            if (a.getStatus() != Article.Status.PUBLISHED) continue;
            if (a.getTags() == null || a.getTags().isBlank()) continue;
            for (String raw : a.getTags().split(",")) {
                String tag = raw.trim();
                if (tag.isEmpty()) continue;
                counter.merge(tag, 1L, Long::sum);
            }
        }

        return counter.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(TAG_CLOUD_LIMIT)
                .map(e -> new TagCount(e.getKey(), e.getValue()))
                .toList();
    }

    /**
     * 活跃用户数（近 7 天）。
     *
     * <p>两部分合并：
     * <ol>
     *   <li>近 7 天发过评论的用户（精确）</li>
     *   <li>近 7 天发过文章的用户（近似「活跃」）</li>
     * </ol>
     *
     * <p>没有精确的登录日志，所以这只是一个「有活动痕迹」的近似值。
     * 看板上标注为活跃用户即可，不必较真。
     */
    private long countActiveUsers() {
        Instant since = Instant.now().minus(ACTIVE_WINDOW_DAYS, ChronoUnit.DAYS);

        var commentAuthors = commentRepository.findDistinctAuthorIdAfter(since);
        var articleAuthors = articleRepository.findDistinctAuthorIdAfter(since);

        java.util.Set<Long> ids = new java.util.HashSet<>(commentAuthors);
        ids.addAll(articleAuthors);
        // 无主文章（authorId 为 null）不算用户
        ids.remove(null);
        return ids.size();
    }

    /** 按字符截断，超长加省略号 */
    private static String truncate(String s) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() <= COMMENT_SUMMARY_LENGTH
                ? t
                : t.substring(0, COMMENT_SUMMARY_LENGTH) + "…";
    }
}
