package com.nebula.blog.comment;

import com.nebula.blog.article.Article;
import com.nebula.blog.article.ArticleNotFoundException;
import com.nebula.blog.article.ArticleRepository;
import com.nebula.blog.auth.ForbiddenException;
import com.nebula.blog.user.User;
import com.nebula.blog.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 评论业务逻辑。
 *
 * <h3>三层结构</h3>
 *
 * <pre>
 * 主评论 A          parentId = null
 *   ├─ 回复 A1       parentId = A.id
 *   └─ 回复 A2       parentId = A.id
 * 主评论 B          parentId = null
 *   └─ 回复 B1       parentId = B.id
 * </pre>
 *
 * <p>查询时两次取数（主评论 + 所有回复），在内存里按 parentId 组装 ——
 * 比每条主评论单独查一次回复的 N+1 查询好。
 *
 * <h3>回复为什么只能有一层</h3>
 *
 * <p>{@link #reply} 里校验 {@code parentId} 必须指向一条主评论。
 * 如果允许回复的回复，就会变成无限嵌套的树：
 * <ul>
 *   <li>移动端排版会崩（缩进越来越深）</li>
 *   <li>查询要递归，数据库不擅长</li>
 *   <li>「楼中楼」的上下文会丢失 —— 你回复的是 A1，但 A1 回复的是 A，
 *       读者看到 A2 挂在 A 下面，不知道你在跟谁说话</li>
 * </ul>
 *
 * <p>真需要更深层的讨论，去论坛。博客评论是轻量互动。
 *
 * @author nebula
 */
@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final ArticleRepository articleRepository;
    private final UserRepository userRepository;

    public CommentService(CommentRepository commentRepository,
                          ArticleRepository articleRepository,
                          UserRepository userRepository) {
        this.commentRepository = commentRepository;
        this.articleRepository = articleRepository;
        this.userRepository = userRepository;
    }

    /**
     * 某篇文章的评论树（主评论 + 各自的回复）。
     *
     * <p>只查已发布文章 —— 草稿的评论不该被看到
     * （草稿本身前台就看不到，评论自然也不该）。
     *
     * @throws ArticleNotFoundException 文章不存在或未发布
     */
    @Transactional(readOnly = true)
    public List<CommentResponse> listByArticle(String slug) {
        Article article = articleRepository
                .findBySlugAndStatus(slug, Article.Status.PUBLISHED)
                .orElseThrow(() -> new ArticleNotFoundException(slug));

        List<Comment> roots = commentRepository
                .findByArticleIdAndParentIdIsNullOrderByCreatedAtAsc(article.getId());
        List<Comment> replies = commentRepository
                .findByArticleIdAndParentIdIsNotNullOrderByCreatedAtAsc(article.getId());

        // 按 parentId 分组 —— O(n) 一次遍历，不是每条主评论查一次
        Map<Long, List<CommentResponse>> grouped = new LinkedHashMap<>();
        for (Comment r : replies) {
            if (r.getReview() != Comment.Review.APPROVED) continue;
            grouped.computeIfAbsent(r.getParentId(), k -> new ArrayList<>())
                    .add(CommentResponse.of(r));
        }

        return roots.stream().filter(c -> c.getReview() == Comment.Review.APPROVED)
                .map(root -> CommentResponse.of(root, grouped.getOrDefault(root.getId(), List.of())))
                .toList();
    }

    /**
     * 发表评论。
     *
     * <p>{@code authorName} 在这里冗余存进评论 —— 见 {@link Comment} 类注释。
     * 每次发评论查一次用户（{@code @RequireAuth} 刚查过，这里是同一次事务内的
     * 第二次查询，代价可忽略）。
     *
     * @param articleSlug 文章 slug
     * @param req         请求体
     * @param authorId    当前登录用户 id（来自 SecurityContext，不信任前端）
     * @throws ArticleNotFoundException  文章不存在或未发布
     * @throws CommentNotFoundException 回复的父评论不存在
     * @throws IllegalArgumentException  回复的父评论不属于这篇文章
     */
    @Transactional
    public CommentResponse create(String articleSlug, CommentRequest req, Long authorId) {
        Article article = articleRepository
                .findBySlugAndStatus(articleSlug, Article.Status.PUBLISHED)
                .orElseThrow(() -> new ArticleNotFoundException(articleSlug));

        // 回复校验：parentId 必须指向同一篇文章的主评论
        Long parentId = req.parentId();
        if (parentId != null) {
            if (!commentRepository.existsByIdAndArticleId(parentId, article.getId())) {
                // 区分「不存在」和「不属于这篇文章」—— 前者 404，后者 400
                boolean exists = commentRepository.existsById(parentId);
                if (!exists) {
                    throw new CommentNotFoundException(parentId);
                }
                throw new IllegalArgumentException("回复的评论不属于这篇文章");
            }

            // 两级限制：父评论必须是主评论（parentId 为 null）
            Comment parent = commentRepository.findById(parentId)
                    .orElseThrow(() -> new CommentNotFoundException(parentId));
            if (parent.getParentId() != null) {
                throw new IllegalArgumentException("回复的回复请直接回复原评论（只支持一层回复）");
            }
        }

        User author = userRepository.findById(authorId)
                .orElseThrow(() -> new IllegalStateException("评论者账号不存在"));

        // 冗余显示名：见 Comment 类注释
        String displayName = author.getDisplayName() != null && !author.getDisplayName().isBlank()
                ? author.getDisplayName()
                : author.getUsername();

        Comment comment = new Comment(article.getId(), parentId, authorId,
                displayName, req.content().trim());
        if (author.getRole() != User.Role.ADMIN) comment.setReview(Comment.Review.PENDING);
        return CommentResponse.of(commentRepository.save(comment));
    }

    /**
     * 删除评论。
     *
     * <p>三种人能删：
     * <ol>
     *   <li>评论作者本人</li>
     *   <li>文章作者（删自己文章下的评论）</li>
     *   <li>管理员</li>
     * </ol>
     *
     * <p>为什么文章作者能删：评论是挂在他文章下的，
     * 他有权清理自己文章的讨论区。这是博客的常规做法。
     *
     * <p>删主评论时一并删掉它的回复 —— 否则回复会变成孤儿
     * （{@code parentId} 指向不存在的评论，前端查树时会漏掉）。
     *
     * @throws ForbiddenException      无权删除
     * @throws CommentNotFoundException 评论不存在
     */
    @Transactional
    public void delete(Long commentId, Long operatorId, boolean isAdmin) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new CommentNotFoundException(commentId));

        boolean isAuthor = operatorId != null && operatorId.equals(comment.getAuthorId());

        // 文章作者也能删自己文章下的评论
        boolean isArticleOwner = false;
        if (!isAuthor && !isAdmin && operatorId != null) {
            isArticleOwner = articleRepository.findById(comment.getArticleId())
                    .map(a -> operatorId.equals(a.getAuthorId()))
                    .orElse(false);
        }

        if (!isAuthor && !isArticleOwner && !isAdmin) {
            throw new ForbiddenException("只能删除自己的评论");
        }

        // 删主评论时连它的回复一起删
        if (comment.getParentId() == null) {
            commentRepository.findByArticleIdAndParentIdIsNotNullOrderByCreatedAtAsc(
                            comment.getArticleId())
                    .stream()
                    .filter(r -> comment.getId().equals(r.getParentId()))
                    .forEach(commentRepository::delete);
        }

        commentRepository.delete(comment);
    }

    /**
     * 删用户时清掉他的评论。
     *
     * <p>和删文章的策略一致：有评论的用户不能直接删
     * （见 {@code AdminUserService}）。这个方法留给将来
     * 「转移评论」或「级联清理」时用，当前没有调用方 ——
     * 但删用户的校验要用 {@link #countByAuthor}。
     */
    @Transactional
    public void deleteByAuthor(Long authorId) {
        commentRepository.findAll().stream()
                .filter(c -> authorId.equals(c.getAuthorId()))
                .forEach(commentRepository::delete);
    }

    /** 某用户的评论数（删用户前校验用） */
    @Transactional(readOnly = true)
    public long countByAuthor(Long authorId) {
        return commentRepository.countByAuthorId(authorId);
    }

    /** 某用户是否评论过 */
    @Transactional(readOnly = true)
    public boolean hasCommentedBy(Long authorId) {
        return commentRepository.existsByAuthorId(authorId);
    }
}
