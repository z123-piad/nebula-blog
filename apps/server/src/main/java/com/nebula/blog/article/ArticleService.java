package com.nebula.blog.article;

import com.nebula.blog.auth.ForbiddenException;
import com.nebula.blog.comment.CommentRepository;
import com.nebula.blog.search.HybridSearchService;
import org.springframework.context.ApplicationEventPublisher;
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

    /**
     * 事件发布器 —— 文章变更时通知搜索模块同步索引。
     *
     * <p>为什么用事件而不是直接注入 {@code HybridSearchService}：
     * 那会造成 article → search 的循环依赖（search 已经依赖
     * ArticleRepository 读数据）。事件让依赖变成单向的。
     */
    private final ApplicationEventPublisher events;

    /**
     * 混合检索服务。
     *
     * <p>这里注入它是为了「有关键词时走混合检索」。
     * 注意它又依赖 ArticleRepository，但那个依赖是 search → article，
     * 而这里 article → search，两边各拿一半 —— 用事件解耦的是
     * 索引同步那条链路，读取链路是同步调用，没环。
     */
    private final HybridSearchService searchService;
    private final RevisionRepository revisions;

    public ArticleService(ArticleRepository repository, CommentRepository commentRepository,
                          ApplicationEventPublisher events, HybridSearchService searchService, RevisionRepository revisions) {
        this.revisions = revisions;
        this.repository = repository;
        this.commentRepository = commentRepository;
        this.events = events;
        this.searchService = searchService;
    }

    /**
     * 分页查询已发布的文章。
     *
     * @param keyword 关键词，可为 null
     * @param tag     标签，可为 null
     * @param categoryId 分类 id，可为 null
     */
    @Transactional(readOnly = true)
    public Page<ArticleResponse> search(String keyword, String tag, Long categoryId,
                                        Pageable pageable) {
        // 空字符串统一当作 null，避免 SQL 里出现 LIKE '%%'
        String k = blankToNull(keyword);
        String t = blankToNull(tag);

        // 有关键词且没指定标签时走混合检索（ES + 向量 + RRF）。
        // 指定了标签就退回 LIKE —— 标签筛选是精确匹配，
        // 混合检索的语义相关度排序对它没意义。
        // 分类筛选也走 LIKE：分类是精确 id 匹配，同理。
        if (k != null && t == null && categoryId == null) {
            return searchService.search(k, pageable);
        }

        return repository.searchPublished(k, t, categoryId, pageable)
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
        // categoryId 可空，前端不传就是 null（未分类）。
        // 这里不做「分类是否存在」的校验 —— 那是 CategoryService 的职责，
        // 而且分类 id 由下拉框给出，正常路径不会出现脏值。
        a.setCategoryId(req.categoryId());
        a.setStatus(req.status() == null ? Article.Status.DRAFT : req.status());
        a.configure(req);
        Article saved = repository.saveAndFlush(a);
        publishChanged(saved);
        return ArticleResponse.detailOf(saved);
    }

    private Article requireEditable(String slug, Long operatorId, boolean admin) {
        Article a = repository.findBySlug(slug)
                .orElseThrow(() -> new ArticleNotFoundException(slug));

        if (!admin && (operatorId == null || !operatorId.equals(a.getAuthorId()))) {
            throw new ForbiddenException("只能编辑自己的文章");
        }
        return a;
    }

    @Transactional(readOnly = true)
    public ArticleResponse editable(String slug, Long operatorId, boolean admin) {
        return ArticleResponse.detailOf(requireEditable(slug, operatorId, admin));
    }

    @Transactional
    public ArticleResponse update(String slug, ArticleRequest req, Long operatorId, boolean admin) {
        Article a = requireEditable(slug, operatorId, admin);
        revisions.save(new Revision(a));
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
        a.setCategoryId(req.categoryId());
        if (req.status() != null) {
            a.setStatus(req.status());
        }
        a.configure(req);
        Article saved = repository.saveAndFlush(a);
        publishChanged(saved);
        return ArticleResponse.detailOf(saved);
    }

    /**
     * 软删除文章（进回收站）。
     *
     * <p>只标 {@code deletedAt}，不清评论 —— 回收站里恢复时评论要还在。
     * 前台/搜索/分类计数一律过滤 {@code deletedAt IS NULL}，
     * 所以进了回收站的文章对外不可见。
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

        a.setDeletedAt(java.time.Instant.now());
        repository.save(a);
        // 删除也发事件，让搜索模块把索引清掉
        events.publishEvent(new HybridSearchService.ArticleChangedEvent(a, true));
    }

    /**
     * 从回收站恢复文章。
     *
     * 数据库全局唯一约束为回收站文章保留原地址。
     * @throws ArticleNotFoundException 不在回收站
     */
    @Transactional
    public void restore(String slug) {
        Article a = repository.findDeletedBySlug(slug)
                .orElseThrow(() -> new ArticleNotFoundException(slug));

        a.setDeletedAt(null);
        repository.save(a);
        // 恢复也发事件，重新进搜索索引
        events.publishEvent(new HybridSearchService.ArticleChangedEvent(a, false));
    }

    /**
     * 从回收站永久删除（真删）。
     *
     * <p>连带删评论和搜索索引 —— 不可恢复，调用方必须二次确认。
     */
    @Transactional
    public void purge(String slug) {
        Article a = repository.findDeletedBySlug(slug)
                .orElseThrow(() -> new ArticleNotFoundException(slug));

        commentRepository.deleteByArticleId(a.getId());
        revisions.deleteByArticleId(a.getId());
        repository.delete(a);
        events.publishEvent(new HybridSearchService.ArticleChangedEvent(a, true));
    }

    /**
     * 发布文章变更事件。
     *
     * <p>{@code AFTER_COMMIT} 的监听器会在事务真正提交后才执行，
     * 所以这里不用等 —— 发出去就行，回滚时监听器不会跑。
     */
    @Transactional(readOnly = true)
    public List<Revision> history(String slug, Long operatorId, boolean admin) {
        return revisions.findTop30ByArticleIdOrderByIdDesc(requireEditable(slug, operatorId, admin).getId());
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 30000)
    @Transactional
    public void publishDue() {
        for (Article a : repository.findByScheduledAtLessThanEqualAndDeletedAtIsNull(java.time.Instant.now())) {
            a.schedule(null);
            a.setStatus(Article.Status.PUBLISHED);
            a.setPublishedAt(java.time.Instant.now());
            publishChanged(a);
        }
    }

    private void publishChanged(Article a) {
        events.publishEvent(new HybridSearchService.ArticleChangedEvent(a, false));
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
                        Article.Status.PUBLISHED, current.getPublishedAt()).stream()
                .findFirst()
                .map(ArticleResponse::summaryOf)
                .orElse(null);

        ArticleResponse next = repository.findFirstByStatusAndPublishedAtAfterOrderByPublishedAtAsc(
                        Article.Status.PUBLISHED, current.getPublishedAt()).stream()
                .findFirst()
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
        return repository.findByStatusAndDeletedAtIsNull(Article.Status.PUBLISHED).stream()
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

    /** Check the entire selection under a write lock before changing visibility. */
    @Transactional
    public int batchStatus(java.util.Set<Long> ids, Article.Status target) {
        var rows=repository.lockActive(ids);
        if(rows.size()!=ids.size()) throw new IllegalArgumentException("部分文章已删除，请刷新列表后重试");
        int changed=0;
        var now=java.time.Instant.now();
        for(Article row:rows) {
            if(row.getStatus()==target && row.getScheduledAt()==null) continue;
            revisions.save(new Revision(row));
            row.schedule(null);
            row.setStatus(target);
            row.setPublishedAt(target==Article.Status.PUBLISHED?now:null);
            publishChanged(row);
            changed++;
        }
        return changed;
    }
}
