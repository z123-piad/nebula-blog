package com.nebula.blog.category;

import com.nebula.blog.article.Article;
import com.nebula.blog.article.ArticleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 分类业务逻辑。
 *
 * <h3>为什么分类要单独一个 Service</h3>
 *
 * <p>分类的读写逻辑很薄（查列表、增删改），但有几个细节不能散在
 * Controller 里：
 * <ul>
 *   <li>slug 规范化 + 冲突校验 —— 和文章是同一套规则</li>
 *   <li>删除时「有没有文章挂在下面」的判断</li>
 *   <li>文章计数的口径（只数已发布）</li>
 * </ul>
 *
 * <p>另外 {@code CategoryRepository} 依赖 {@code Article}（计数），
 * 而 {@code Article} 又可能反过来读分类 —— service 层把这层关系
 * 收口在一处，Controller 只做参数绑定和状态码。
 *
 * @author nebula
 */
@Service
public class CategoryService {

    private final CategoryRepository repository;
    private final ArticleRepository articleRepository;

    public CategoryService(CategoryRepository repository,
                           ArticleRepository articleRepository) {
        this.repository = repository;
        this.articleRepository = articleRepository;
    }

    /**
     * 全部分类，按 sort 升序，带已发布文章计数。
     *
     * <p>计数一次 GROUP BY 查完再组装，避免「每个分类查一次」的 N+1。
     * 分类数量少（几十个），但 N+1 在分类数涨到几百时会明显拖慢
     * 首页侧栏 —— 而首页是访问量最大的页面。
     */
    @Transactional(readOnly = true)
    public List<CategoryResponse> listAll() {
        List<Category> categories = repository.findAllByOrderBySortAsc();

        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : repository.countPublishedGroupByCategoryId(Article.Status.PUBLISHED)) {
            Long categoryId = (Long) row[0];
            Long count = (Long) row[1];
            if (categoryId != null && count != null) {
                counts.put(categoryId, count);
            }
        }

        return categories.stream()
                .map(c -> CategoryResponse.from(c, counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    /**
     * 按 slug 查单个分类（前台分类页头用）。
     *
     * @throws CategoryNotFoundException 不存在
     */
    @Transactional(readOnly = true)
    public CategoryResponse getBySlug(String slug) {
        Category c = repository.findBySlug(slug)
                .orElseThrow(() -> new CategoryNotFoundException(slug));
        long count = repository.countPublishedByCategoryId(c.getId(), Article.Status.PUBLISHED);
        return CategoryResponse.from(c, count);
    }

    /**
     * 创建分类。
     *
     * @throws CategorySlugConflictException slug 已存在
     * @throws IllegalArgumentException      规范化后为空
     */
    @Transactional
    public CategoryResponse create(CategoryRequest req) {
        String slug = CategoryRequest.normalizeSlug(req.slug());
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("slug 规范化后为空");
        }
        if (repository.existsBySlug(slug)) {
            throw new CategorySlugConflictException(slug);
        }

        Category c = new Category(slug, req.name(), req.description(),
                req.sort() == null ? 0 : req.sort());
        Category saved = repository.save(c);
        return CategoryResponse.from(saved);
    }

    /**
     * 更新分类。
     *
     * <p>slug 可以改，但要查重 —— 和文章的 slug 更新逻辑一致。
     *
     * @throws CategoryNotFoundException    不存在
     * @throws CategorySlugConflictException 新 slug 被占用
     */
    @Transactional
    public CategoryResponse update(Long id, CategoryRequest req) {
        Category c = repository.findById(id)
                .orElseThrow(() -> new CategoryNotFoundException(id));

        String newSlug = CategoryRequest.normalizeSlug(req.slug());
        if (newSlug != null && !newSlug.isBlank() && !newSlug.equals(c.getSlug())) {
            if (repository.existsBySlug(newSlug)) {
                throw new CategorySlugConflictException(newSlug);
            }
            c.setSlug(newSlug);
        }

        c.setName(req.name());
        c.setDescription(req.description());
        if (req.sort() != null) {
            c.setSort(req.sort());
        }

        Category saved = repository.save(c);
        long count = repository.countPublishedByCategoryId(saved.getId(), Article.Status.PUBLISHED);
        return CategoryResponse.from(saved, count);
    }

    /**
     * 删除分类。
     *
     * <h3>为什么「有文章的分类不能删」而不是级联置空</h3>
     *
     * <p>两条路都能走，选了更保守的那条：
     * <ul>
     *   <li><b>拒绝删除</b>（当前实现）—— 用户必须先移走或删除文章，
     *       操作可预期，不会出现「我删了分类，文章突然变未分类」的意外</li>
     *   <li>级联把 {@code article.categoryId} 置 null —— 省事，
     *       但批量操作后用户很难发现哪些文章被改了</li>
     * </ul>
     *
     * <p>真实博客的分类数量少、变动不频繁，「先移走再删」的代价很低，
     * 而误删后逐篇检查的代价很高。所以选拒绝。
     *
     * <p>注意这里查的是「全部状态」而不只是已发布 —— 草稿也算
     * 「有文章挂在下面」。只查已发布会出现「删了分类，草稿的
     * categoryId 悬空」的情况。
     *
     * @throws CategoryNotFoundException 不存在
     * @throws IllegalStateException     分类下还有文章
     */
    @Transactional
    public void delete(Long id) {
        Category c = repository.findById(id)
                .orElseThrow(() -> new CategoryNotFoundException(id));

        long attached = articleRepository.countByCategoryIdAndDeletedAtIsNull(id);
        if (attached > 0) {
            throw new IllegalStateException(
                    "分类下还有 " + attached + " 篇文章，请先移走或删除它们");
        }

        repository.delete(c);
    }
}
