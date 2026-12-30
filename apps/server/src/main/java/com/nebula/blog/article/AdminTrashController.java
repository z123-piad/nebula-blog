package com.nebula.blog.article;

import com.nebula.blog.auth.RequireAdmin;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 回收站管理接口（仅管理员）。
 *
 * <p>文章删除是软删除（{@code deletedAt} 非空），回收站页能看到
 * 并恢复/永久删除。30 天自动清理是后续定时任务，这里先手动。
 *
 * <p>路径挂在 {@code /api/admin/trash} 而不是 {@code /api/admin/articles}：
 * 回收站是独立视图（列表、恢复、永久删除都不同），混在一起会让
 * {@code AdminArticleController} 变成上帝控制器。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/admin/trash")
public class AdminTrashController {

    private final ArticleService service;
    private final ArticleRepository repository;

    public AdminTrashController(ArticleService service, ArticleRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    /**
     * 回收站列表（分页，按删除时间倒序）。
     *
     * <p>返回 {@code ArticleResponse}：回收站要显示标题/分类/删除时间，
     * 复用已有 DTO 而不是新造一个。
     */
    @RequireAdmin
    @GetMapping
    public Page<ArticleResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return repository.findDeleted(
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50)), Sort.by(Sort.Direction.DESC, "id")))
                .map(ArticleResponse::summaryOf);
    }

    /** 从回收站恢复 */
    @RequireAdmin
    @PostMapping("/{slug}/restore")
    public ResponseEntity<Void> restore(@PathVariable String slug) {
        service.restore(slug);
        return ResponseEntity.noContent().build();
    }

    /** 永久删除（真删，不可恢复；调用方必须二次确认） */
    @RequireAdmin
    @DeleteMapping("/{slug}")
    public ResponseEntity<Void> purge(@PathVariable String slug) {
        service.purge(slug);
        return ResponseEntity.noContent().build();
    }
}
