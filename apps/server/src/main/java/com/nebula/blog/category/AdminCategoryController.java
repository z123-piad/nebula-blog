package com.nebula.blog.category;

import com.nebula.blog.auth.RequireAdmin;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 分类管理接口（管理后台）。
 *
 * <p>全部标注 {@code @RequireAdmin}：未登录 401，已登录非管理员 403。
 *
 * <p>路径放 {@code /api/admin/categories}，和业务接口分开 ——
 * 一眼能看出哪些是内部管理功能。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/admin/categories")
public class AdminCategoryController {

    private final CategoryService service;

    public AdminCategoryController(CategoryService service) {
        this.service = service;
    }

    /** 全部分类（管理列表，带计数） */
    @RequireAdmin
    @GetMapping
    public List<CategoryResponse> list() {
        return service.listAll();
    }

    /** 创建分类 */
    @RequireAdmin
    @PostMapping
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CategoryRequest req) {
        CategoryResponse created = service.create(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /** 更新分类 */
    @RequireAdmin
    @PutMapping("/{id}")
    public CategoryResponse update(@PathVariable Long id,
                                   @Valid @RequestBody CategoryRequest req) {
        return service.update(id, req);
    }

    /**
     * 删除分类。
     *
     * <p>分类下还有文章时返回 400（{@code IllegalStateException} → 400），
     * message 里带数量，前端直接展示。
     */
    @RequireAdmin
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
