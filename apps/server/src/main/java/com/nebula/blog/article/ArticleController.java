package com.nebula.blog.article;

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
 * <p>后台（M2 加鉴权，目前开放）：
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

    public ArticleController(ArticleService service) {
        this.service = service;
    }

    /**
     * 分页列表。
     *
     * @param page    页码，从 0 开始
     * @param size    每页条数，上限 50
     * @param keyword 关键词
     * @param tag     标签
     */
    @GetMapping("/articles")
    public Page<ArticleResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String tag) {

        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);

        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "publishedAt"));
        return service.search(keyword, tag, pageable);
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
     * 所有标签。
     */
    @GetMapping("/tags")
    public List<String> tags() {
        return service.allTags();
    }

    /**
     * 创建文章。
     */
    @PostMapping("/articles")
    public ResponseEntity<ArticleResponse> create(@Valid @RequestBody ArticleRequest req) {
        ArticleResponse created = service.create(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * 更新文章。
     */
    @PutMapping("/articles/{slug}")
    public ArticleResponse update(@PathVariable String slug,
                                  @Valid @RequestBody ArticleRequest req) {
        return service.update(slug, req);
    }

    /**
     * 删除文章。
     */
    @DeleteMapping("/articles/{slug}")
    public ResponseEntity<Void> delete(@PathVariable String slug) {
        service.delete(slug);
        return ResponseEntity.noContent().build();
    }
}
