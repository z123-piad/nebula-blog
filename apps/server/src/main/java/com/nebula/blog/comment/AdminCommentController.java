package com.nebula.blog.comment;

import com.nebula.blog.auth.RequireAdmin;
import com.nebula.blog.article.ArticleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理后台接口 —— 评论管理。
 *
 * <h3>为什么单独一个 Controller</h3>
 *
 * <p>前台的 {@code CommentController} 按「文章」组织评论
 * （{@code /api/articles/{slug}/comments}），那是读者视角。
 * 站长要的是「全站评论流」—— 跨文章看谁在说话、删违规评论，
 * 这是完全不同的查询维度，不该塞进前台接口。
 *
 * <h3>关于分页的取舍</h3>
 *
 * <p>返回的是**主评论**分页，每条带它的回复。
 * 这样分页语义清晰（一页 = N 条主评论），也不会因为
 * 一条主评论有几十条回复就把分页撑爆。
 *
 * <p>代价是：如果某条主评论的回复很多，一次响应会偏大。
 * 评论场景里回复通常个位数，可以接受。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/admin/comments")
public class AdminCommentController {

    /** 回复最多带多少条，防止极端情况下响应过大 */
    private static final int MAX_REPLIES_PER_COMMENT = 50;

    private final CommentRepository commentRepository;
    private final ArticleRepository articleRepository;

    public AdminCommentController(CommentRepository commentRepository,
                                  ArticleRepository articleRepository) {
        this.commentRepository = commentRepository;
        this.articleRepository = articleRepository;
    }

    /**
     * 全站评论流（按主评论分页，最新在前）。
     *
     * <p>和前台不同：前台按文章查，这里跨文章查，
     * 并且把所属文章的标题/ slug 一起带出来 ——
     * 站长看到一条评论得知道它在哪篇文章下面。
     *
     * @param page      页码，从 0 开始
     * @param size      每页条数，上限 100
     * @param articleId 按文章筛选，不传则全站
     */
    @RequireAdmin(also = com.nebula.blog.user.User.Role.MODERATOR)
    @PutMapping("/{id}/review")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    @org.springframework.transaction.annotation.Transactional
    public void review(@PathVariable Long id, @RequestParam Comment.Review status) {
        Comment c = commentRepository.findById(id).orElseThrow(() -> new CommentNotFoundException(id));
        c.setReview(status);
    }

    @RequireAdmin(also = com.nebula.blog.user.User.Role.MODERATOR)
    @GetMapping
    public Page<AdminCommentResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long articleId) {

        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);

        PageRequest pageable = PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<Comment> roots;
        if (articleId == null) {
            roots = commentRepository.findByParentIdIsNull(pageable);
        } else {
            roots = commentRepository.findByArticleIdAndParentIdIsNull(
                    articleId, pageable);
        }

        // 一次性取出本页所有主评论的回复，避免 N+1
        List<Long> rootIds = roots.getContent().stream().map(Comment::getId).toList();
        Map<Long, List<AdminCommentResponse.ReplyItem>> repliesByRoot = new LinkedHashMap<>();
        if (!rootIds.isEmpty()) {
            for (Comment c : commentRepository.findRepliesByRootIds(rootIds)) {
                repliesByRoot.computeIfAbsent(c.getParentId(), k -> new ArrayList<>())
                        .add(new AdminCommentResponse.ReplyItem(
                                c.getId(), c.getAuthorId(), c.getAuthorName(),
                                c.getContent(), c.getCreatedAt(), c.getReview()));
            }
        }

        // 文章信息也一次取全
        Map<Long, AdminCommentResponse.ArticleRef> articles = loadArticles(
                roots.getContent().stream()
                        .map(Comment::getArticleId)
                        .filter(java.util.Objects::nonNull)
                        .distinct()
                        .toList());

        return roots.map(c -> AdminCommentResponse.from(
                c,
                articles.get(c.getArticleId()),
                repliesByRoot.getOrDefault(c.getId(), List.of())
        ));
    }

    /**
     * 批量取文章信息。
     *
     * <p>一次查询而不是循环 findById —— 一页最多 100 条主评论，
     * 循环查就是 100 次往返。
     */
    private Map<Long, AdminCommentResponse.ArticleRef> loadArticles(List<Long> ids) {
        Map<Long, AdminCommentResponse.ArticleRef> map = new LinkedHashMap<>();
        if (ids.isEmpty()) return map;
        for (var a : articleRepository.findAllById(ids)) {
            map.put(a.getId(), new AdminCommentResponse.ArticleRef(
                    a.getId(), a.getSlug(), a.getTitle()));
        }
        return map;
    }
}
