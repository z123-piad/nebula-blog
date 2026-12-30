package com.nebula.blog.comment;

import com.nebula.blog.auth.RequireAuth;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 评论接口。
 *
 * <p>全部挂在文章下面（{@code /api/articles/{slug}/comments}）——
 * 评论不能脱离文章独立存在，所以路径上就体现从属关系，
 * 而不是做一个 {@code /api/comments?articleId=x} 的平铺接口。
 *
 * <p>前台（匿名可访问）：
 * <ul>
 *   <li>{@code GET /api/articles/{slug}/comments} - 评论树</li>
 * </ul>
 *
 * <p>需要登录：
 * <ul>
 *   <li>{@code POST /api/articles/{slug}/comments} - 发表（可带 parentId 回复）</li>
 *   <li>{@code DELETE /api/comments/{id}} - 删除（作者本人/文章作者/管理员）</li>
 * </ul>
 *
 * <p>删除接口放在 {@code /api/comments/{id}} 而不是文章路径下 ——
 * 删除是按评论 id 定位的，和文章 slug 无关。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api")
public class CommentController {
    @org.springframework.beans.factory.annotation.Autowired
    private com.nebula.blog.cache.RequestGuard guard;

    private final CommentService service;

    public CommentController(CommentService service) {
        this.service = service;
    }

    /**
     * 某篇文章的评论树（主评论 + 回复）。
     *
     * <p>匿名可访问 —— 评论区是公开内容，不需要登录就能看。
     * 发表才需要登录。
     */
    @GetMapping("/articles/{slug}/comments")
    public List<CommentResponse> list(@PathVariable String slug) {
        return service.listByArticle(slug);
    }

    /**
     * 发表评论 / 回复。
     *
     * <p>{@code parentId} 为 null 是主评论，非空是回复。
     * 回复只能挂主评论下面（一层限制，见 {@code CommentService}）。
     */
    @RequireAuth
    @PostMapping("/articles/{slug}/comments")
    public ResponseEntity<CommentResponse> create(@PathVariable String slug,
                                                  @Valid @RequestBody CommentRequest req) {
        guard.limit("comment:" + currentUserId(), 10, 60);
        CommentResponse created = service.create(slug, req, currentUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * 删除评论。
     *
     * <p>三层权限，全部在 {@code CommentService.delete} 里判断：
     * <ol>
     *   <li>评论作者本人</li>
     *   <li>文章作者（删自己文章下的评论）</li>
     *   <li>管理员</li>
     * </ol>
     *
     * <p>这里只标 {@code @RequireAuth} —— 切面保证「至少登录」，
     * 具体谁能删交给 service。为什么不标 {@code @RequireAdmin}：
     * 那样普通用户删自己的评论会被切面拦成 403，
     * 而实际上他有权删。
     *
     * <p>service 里的判断需要查文章的 authorId，那是业务逻辑，
     * 放在 web 层不合适。切面只管「登录了没」，不管「是不是你的」。
     */
    @RequireAuth
    @DeleteMapping("/comments/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id, currentUserId(), isAdmin());
        return ResponseEntity.noContent().build();
    }

    /**
     * 当前用户是否管理员。
     *
     * <p>和 {@code ArticleController} 里的同名方法重复 ——
     * 故意不抽公共类：抽出来要引入一个「web 层工具」，
     * 而这个方法只有两行。等第三个 controller 再用到时再抽。
     */
    private boolean isAdmin() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /** 从 SecurityContext 取当前登录用户 id */
    private Long currentUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Long id)) {
            throw new IllegalStateException("无法获取当前用户，接口缺少 @RequireAuth?");
        }
        return id;
    }
}
