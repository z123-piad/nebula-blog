package com.nebula.blog.article;

import com.nebula.blog.auth.ForbiddenException;
import com.nebula.blog.comment.CommentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 文章业务逻辑。
 *
 * <p>把「slug 规范化 + 冲突校验 + 阅读量自增」这些不属于
 * 控制器也不属于实体的逻辑集中在这里。
 *
 * @author nebula
 */
@Service
public class ArticleService {

    private final ArticleRepository repository;

    /**
     * 评论仓储 —— 只为删文章时清掉评论。
     *
     * <p>为什么直接注入 Repository 而不是 {@code CommentService}：
     * 删文章的事务边界在 {@code ArticleService.delete} 里，
     * 如果调 {@code CommentService.deleteByAuthor} 之类的方法，
     * 就变成「service 调 service」，而且那个方法的语义是按作者删，
     * 不是按文章删。直接操作仓储更直白，也避免自调用导致
     * {@code @Transactional} 失效的问题。
     */
    private final CommentRepository commentRepository;

    public ArticleService(ArticleRepository repository, CommentRepository commentRepository) {
        this.repository = repository;
        this.commentRepository = commentRepository;
    }

    /**
     * 分页查询已发布的文章。
     *
     * @param keyword 关键词，可为 null
     * @param tag     标签，可为 null
     */
    @Transactional(readOnly = true)
    public Page<ArticleResponse> search(String keyword, String tag, Pageable pageable) {
        // 空字符串统一当作 null，避免 SQL 里出现 LIKE '%%'
        String k = blankToNull(keyword);
        String t = blankToNull(tag);
        return repository.searchPublished(k, t, pageable)
                .map(ArticleResponse::summaryOf);
    }

    /**
     * 按 slug 查详情。
     *
     * @throws ArticleNotFoundException 不存在或未发布
     */
    @Transactional(readOnly = true)
    public ArticleResponse getPublished(String slug) {
        Article a = repository.findBySlugAndStatus(slug, Article.Status.PUBLISHED)
                .orElseThrow(() -> new ArticleNotFoundException(slug));
        return ArticleResponse.detailOf(a);
    }

    /**
     * 创建文章。
     *
     * <p>把作者 id 从 SecurityContext 取出来存进文章 ——
     * {@code @RequireAuth} 已经保证请求一定带了有效登录态，
     * 所以这里取不到就是程序 bug，宁可报错也不要存个 null 进去。
     *
     * <p>为什么要存：没有作者就无法做「删除用户前检查他有没有文章」，
     * 也无法将来做「某人的文章列表」。
     *
     * @throws SlugConflictException slug 已存在
     */
    @Transactional
    public ArticleResponse create(ArticleRequest req, Long authorId) {
        String slug = ArticleRequest.normalizeSlug(req.slug());
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("slug 规范化后为空");
        }
        if (repository.existsBySlug(slug)) {
            throw new SlugConflictException(slug);
        }

        Article a = new Article();
        a.setAuthorId(authorId);
        a.setSlug(slug);
        a.setTitle(req.title());
        a.setSummary(req.summary());
        a.setContent(req.content());
        a.setTags(req.tags());
        a.setStatus(req.status() == null ? Article.Status.DRAFT : req.status());
        return ArticleResponse.detailOf(repository.save(a));
    }

    /**
     * 更新文章。只允许改内容类字段，不改 id / 阅读量。
     */
    @Transactional
    public ArticleResponse update(String slug, ArticleRequest req) {
        Article a = repository.findBySlug(slug)
                .orElseThrow(() -> new ArticleNotFoundException(slug));

        // 如果改了 slug，要校验新的 slug 没被占用
        String newSlug = ArticleRequest.normalizeSlug(req.slug());
        if (newSlug != null && !newSlug.isBlank() && !newSlug.equals(a.getSlug())) {
            if (repository.existsBySlug(newSlug)) {
                throw new SlugConflictException(newSlug);
            }
            a.setSlug(newSlug);
        }

        a.setTitle(req.title());
        a.setSummary(req.summary());
        a.setContent(req.content());
        a.setTags(req.tags());
        if (req.status() != null) {
            a.setStatus(req.status());
        }
        return ArticleResponse.detailOf(repository.save(a));
    }

    /**
     * 删除文章。
     *
     * <p>只有作者本人或管理员能删。
     *
     * <p>为什么要这个判断：{@code @RequireAuth} 只保证「登录了」，
     * 不保证「是这篇的作者」。没有这一步，任何登录用户
     * 都能删掉别人的 —— 拿到 slug 就行，slug 还是公开可见的。
     *
     * <p>{@code authorId == null} 是 M2 之前创建的历史文章，
     * 没有作者，只有管理员能删。
     *
     * @throws ForbiddenException 不是作者且不是管理员
     */
    @Transactional
    public void delete(String slug, Long operatorId, boolean isAdmin) {
        Article a = repository.findBySlug(slug)
                .orElseThrow(() -> new ArticleNotFoundException(slug));

        boolean isOwner = operatorId != null && operatorId.equals(a.getAuthorId());
        if (!isOwner && !isAdmin) {
            throw new ForbiddenException("只能删除自己的文章");
        }

        // 清掉这篇文章的所有评论（主评论 + 回复）。
        // 不清的话评论会变成孤儿 —— articleId 指向不存在的文章，
        // 前端按 slug 查评论时永远查不到，但数据还在库里。
        commentRepository.deleteByArticleId(a.getId());

        repository.delete(a);
    }

    /**
     * 邻近文章。
     *
     * <p>按 publishedAt 排序：
     * <ul>
     *   <li>prev = 时间更早的那篇（publishedAt < 当前）</li>
     *   <li>next = 时间更晚的那篇（publishedAt > 当前）</li>
     * </ul>
     */
    @Transactional(readOnly = true)
    public NeighborResponse getNeighbors(String slug) {
        Article current = repository.findBySlugAndStatus(slug, Article.Status.PUBLISHED)
                .orElseThrow(() -> new ArticleNotFoundException(slug));

        ArticleResponse prev = repository.findFirstByStatusAndPublishedAtBeforeOrderByPublishedAtDesc(
                        Article.Status.PUBLISHED, current.getPublishedAt())
                .map(ArticleResponse::summaryOf)
                .orElse(null);

        ArticleResponse next = repository.findFirstByStatusAndPublishedAtAfterOrderByPublishedAtAsc(
                        Article.Status.PUBLISHED, current.getPublishedAt())
                .map(ArticleResponse::summaryOf)
                .orElse(null);

        return new NeighborResponse(prev, next);
    }

    /**
     * 阅读量自增。单独抽出来是因为它是一个写操作，
     * 即使只是 +1 也应该有独立的事务边界。
     */
    @Transactional
    public void incrementView(String slug) {
        repository.findBySlugAndStatus(slug, Article.Status.PUBLISHED)
                .ifPresent(a -> {
                    a.setViewCount(a.getViewCount() + 1);
                    repository.save(a);
                });
    }

    /**
     * 获取所有标签（去重），用于标签筛选栏。
     */
    @Transactional(readOnly = true)
    public List<String> allTags() {
        return repository.findAll().stream()
                .filter(a -> a.getStatus() == Article.Status.PUBLISHED)
                .map(Article::getTags)
                .filter(t -> t != null && !t.isBlank())
                .flatMap(t -> List.of(t.split(",")).stream())
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .sorted()
                .toList();
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
