package com.nebula.blog.article;

import com.nebula.blog.auth.RequireAuth;
import com.nebula.blog.search.HybridSearchService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 文章接口。
 *
 * <p>前台（匿名可访问）：
 * <ul>
 *   <li>{@code GET /api/articles} - 分页列表，支持 keyword / tag 筛选</li>
 *   <li>{@code GET /api/articles/{slug}} - 详情（自动 +1 阅读量）</li>
 *   <li>{@code GET /api/tags} - 所有标签</li>
 * </ul>
 *
 * <p>后台（M2 起需要登录）：
 * <ul>
 *   <li>{@code POST /api/articles} - 创建</li>
 *   <li>{@code PUT /api/articles/{slug}} - 更新</li>
 *   <li>{@code DELETE /api/articles/{slug}} - 删除</li>
 * </ul>
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api")
public class ArticleController {

    private static final int MAX_PAGE_SIZE = 50;

    private final ArticleService service;

    private final HybridSearchService searchService;

    public ArticleController(ArticleService service, HybridSearchService searchService) {
        this.service = service;
        this.searchService = searchService;
    }

    /**
     * 分页列表。
     *
     * <p>带 {@code keyword} 时走混合检索（ES 全文 + 向量语义 + RRF 融合），
     * 否则走普通分页。详见 {@link HybridSearchService}。
     *
     * @param page    页码，从 0 开始
     * @param size    每页条数，上限 50
     * @param keyword 关键词
     * @param tag     标签
     * @param categoryId 分类 id，可选
     */
    @GetMapping("/articles")
    public Page<ArticleResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) Long categoryId) {

        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);

        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "publishedAt"));
        return service.search(keyword, tag, categoryId, pageable);
    }

    /**
     * 详情。访问即 +1 阅读量。
     */
    @GetMapping("/articles/{slug}")
    public ArticleResponse detail(@PathVariable String slug) {
        ArticleResponse a = service.getPublished(slug);
        service.incrementView(slug);
        return a;
    }

    /**
     * 邻近文章（上一篇 / 下一篇）。
     *
     * <p>按发布时间倒序排列，所以「上一篇」= 时间更早的那篇，
     * 「下一篇」= 时间更晚的那篇。首页列表也是倒序，保持一致。
     *
     * <p>用 lazy 加载，失败不影响详情页主流程。
     */
    @GetMapping("/articles/{slug}/neighbors")
    public NeighborResponse neighbors(@PathVariable String slug) {
        return service.getNeighbors(slug);
    }

    /**
     * 所有标签。
     */
    @GetMapping("/tags")
    public List<String> tags() {
        return service.allTags();
    }

    /**
     * 创建文章。
     *
     * <p>{@code @RequireAuth} 由 {@code AuthAspect} 拦截：
     * 没登录 → 401，已登录 → 放行。
     */
    @RequireAuth
    @PostMapping("/articles")
    public ResponseEntity<ArticleResponse> create(@Valid @RequestBody ArticleRequest req) {
        // @RequireAuth 已保证登录，这里一定取得到 id
        ArticleResponse created = service.create(req, currentUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * 更新文章。
     */
    @RequireAuth
    @GetMapping("/me/articles/{slug}")
    public ArticleResponse editable(@PathVariable String slug) {
        return service.editable(slug, currentUserId(), canEditAll());
    }

    @RequireAuth
    @GetMapping("/me/articles/{slug}/history")
    public List<Revision> history(@PathVariable String slug) {
        return service.history(slug, currentUserId(), canEditAll());
    }

    @RequireAuth
    @PutMapping("/articles/{slug}")
    public ArticleResponse update(@PathVariable String slug,
                                  @Valid @RequestBody ArticleRequest req) {
        return service.update(slug, req, currentUserId(), canEditAll());
    }

    /**
     * 删除文章。
     */
    @RequireAuth
    @DeleteMapping("/articles/{slug}")
    public ResponseEntity<Void> delete(@PathVariable String slug) {
        service.delete(slug, currentUserId(), isAdmin());
        return ResponseEntity.noContent().build();
    }

    /**
     * 搜索服务的健康状态（管理用）。
     *
     * <p>返回 ES / Ollama 两路是否可用、向量索引里有多少条。
     * 排查「为什么搜索没结果」时先看这个。
     */
    @RequireAuth
    @GetMapping("/search/status")
    public java.util.Map<String, Object> searchStatus() {
        return searchService.status();
    }

    /**
     * 当前用户是否管理员。
     *
     * <p>放在控制器而不是 service 里，是因为 service 的入参
     * 应该是业务概念（作者 id、是否管理员），
     * 而不是「怎么从请求里取值」这种 web 层细节。
     */
    private boolean canEditAll() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return isAdmin() || (auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_EDITOR".equals(a.getAuthority())));
    }

    private boolean isAdmin() {
        var auth = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /**
     * 从 SecurityContext 取当前登录用户 id。
     *
     * <p>{@code @RequireAuth} 已经保证一定有值，
     * 这里再判空是为了万一注解被漏掉时不要 NPE。
     */
    private Long currentUserId() {
        var auth = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Long id)) {
            throw new IllegalStateException("无法获取当前用户，接口缺少 @RequireAuth?");
        }
        return id;
    }
}
