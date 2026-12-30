package com.nebula.blog.article;

import com.nebula.blog.auth.RequireAdmin;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 管理后台接口 —— 文章管理。
 *
 * <h3>和前台 ArticleController 的区别</h3>
 *
 * <p>前台接口（{@code /api/articles}）只返回**已发布**的文章，
 * 草稿对外不可见。管理接口要能看到草稿、能按状态筛选 ——
 * 这是「站长视角」的需求，和「读者视角」混在一起会让
 * 前台接口越来越臃肿。所以分两个 Controller，共享
 * {@code ArticleService} 和仓储，只是查询条件不同。
 *
 * <h3>为什么不重复实现写操作</h3>
 *
 * <p>文章的增删改在前台 {@code ArticleController} 里已经有
 * {@code @RequireAuth} + 归属校验（只能改自己的）。
 * 管理员改任何人的文章走那里就够了，这里只补「总览 + 按状态筛选」，
 * 避免两套写逻辑漂移。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/admin/articles")
public class AdminArticleController {

    private final ArticleRepository repository;
    private final ArticleService service;

    public AdminArticleController(ArticleRepository repository,
                                  ArticleService service) {
        this.repository = repository;
        this.service = service;
    }

    /**
     * 文章总览（含草稿），按更新时间倒序。
     *
     * <p>不走前台的 {@code searchPublished} —— 那个只查已发布，
     * 而且固定按 publishedAt 排序。草稿的 publishedAt 是 null，
     * 排序会乱，所以这里按 updatedAt 排。
     *
     * @param page   页码，从 0 开始
     * @param size   每页条数，上限 100
     * @param status 状态筛选，PUBLISHED/DRAFT，不传则全部
     */
    @RequireAdmin(also = com.nebula.blog.user.User.Role.EDITOR)
    @GetMapping
    public Page<ArticleResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Article.Status status) {

        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);

        Sort sort = Sort.by(Sort.Direction.DESC, "updatedAt");
        PageRequest pageable = PageRequest.of(safePage, safeSize, sort);

        if (status == null) {
            return repository.findByDeletedAtIsNull(pageable).map(ArticleResponse::summaryOf);
        }
        return repository.findByStatus(status, pageable).map(ArticleResponse::summaryOf);
    }

    /**
     * 单篇文章详情（含正文，草稿也能查）。
     *
     * <p>编辑页要拿到完整正文才能改，所以这个接口必须返回 content。
     *
     * @param slug 文章 slug
     */
    @RequireAdmin(also = com.nebula.blog.user.User.Role.EDITOR)
    @GetMapping("/{slug}")
    public ArticleResponse detail(@PathVariable String slug) {
        return repository.findBySlug(slug)
                .map(ArticleResponse::detailOf)
                .orElseThrow(() -> new ArticleNotFoundException(slug));
    }

    /**
     * 删除文章（管理端入口）。
     *
     * <p>直接走 {@link ArticleService#delete}，它已经做了归属校验
     * （作者本人或管理员）—— 管理员一定过。
     *
     * <p>为什么单独一个接口而不是让管理页调前台的 DELETE：
     * 前台接口要带操作人 id（从 SecurityContext 取），
     * 而管理页传的是 slug。语义上「管理员删文章」和
     * 「用户删自己的文章」是两件事，分开放以后也好扩展
     * （比如将来加「归档」而不是真删）。
     *
     * @param slug 文章 slug
     */
    @RequireAdmin
    @DeleteMapping("/{slug}")
    public ResponseEntity<Void> delete(@PathVariable String slug) {
        // @RequireAdmin 已保证是管理员，operatorId 传 null 没关系 ——
        // service 里 isAdmin=true 会直接放行
        service.delete(slug, null, true);
        return ResponseEntity.noContent().build();
    }

    public record Batch(@jakarta.validation.constraints.Size(min=1,max=50)
                        @jakarta.validation.constraints.NotNull java.util.Set<@jakarta.validation.constraints.Positive @jakarta.validation.constraints.NotNull Long> ids,
                        @jakarta.validation.constraints.NotNull Article.Status status) {}

    @RequireAdmin
    @PutMapping("/batch/status")
    public int batch(@jakarta.validation.Valid @RequestBody Batch batch, jakarta.servlet.http.HttpServletRequest request) {
        request.setAttribute("batchSummary",batch.status()+" "+batch.ids());
        return service.batchStatus(batch.ids(),batch.status());
    }
}
