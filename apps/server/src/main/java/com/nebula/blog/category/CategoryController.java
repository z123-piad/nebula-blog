package com.nebula.blog.category;

import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 分类接口（前台，匿名可访问）。
 *
 * <ul>
 *   <li>{@code GET /api/categories} - 全部分类 + 文章计数（侧栏/分类列表用）</li>
 *   <li>{@code GET /api/categories/{slug}} - 单个分类（分类页头用）</li>
 * </ul>
 *
 * <p>增删改在 {@link AdminCategoryController} —— 分类是站点结构，
 * 普通用户不该能改。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    /**
     * 全部分类，按 sort 升序。
     *
     * <p>匿名可访问 —— 首页侧栏、分类列表都是公开内容。
     */
    @GetMapping
    public List<CategoryResponse> list() {
        return service.listAll();
    }

    /**
     * 单个分类。
     *
     * <p>分类页头要显示「共 N 篇 · 最近更新」，所以带计数。
     */
    @GetMapping("/{slug}")
    public CategoryResponse detail(@PathVariable String slug) {
        return service.getBySlug(slug);
    }
}
