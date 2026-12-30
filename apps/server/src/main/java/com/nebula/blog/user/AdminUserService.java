package com.nebula.blog.user;

import com.nebula.blog.article.ArticleRepository;
import com.nebula.blog.auth.UserResponse;
import com.nebula.blog.comment.CommentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 用户管理业务逻辑（管理员用）。
 *
 * <h3>为什么禁用而不是删除</h3>
 *
 * <p>删除用户会让历史文章的作者信息变成孤儿。
 * 禁用（{@code enabled=false}）后：
 * <ul>
 *   <li>不能再登录</li>
 *   <li>历史文章还在，作者名还能显示</li>
 *   <li>如果误操作，改回来就行</li>
 * </ul>
 *
 * <p>真正要删用户，得先处理他写的文章 —— 那是另一个业务流程，现在不做。
 *
 * <h3>为什么改角色不能改自己</h3>
 *
 * <p>如果管理员能把唯一的自己降级，系统就没有管理员了。
 * 这种「把自己锁在门外」的场景必须在业务层挡住，
 * 不能指望管理员自己注意。
 *
 * @author nebula
 */
@Service
public class AdminUserService {

    private final UserRepository userRepository;
    private final ArticleRepository articleRepository;
    private final CommentRepository commentRepository;

    public AdminUserService(UserRepository userRepository,
                            ArticleRepository articleRepository,
                            CommentRepository commentRepository) {
        this.userRepository = userRepository;
        this.articleRepository = articleRepository;
        this.commentRepository = commentRepository;
    }

    /** 分页列出所有用户（管理员用） */
    @Transactional(readOnly = true)
    public Page<UserResponse> list(Pageable pageable) {
        return userRepository.findAll(pageable).map(UserResponse::from);
    }

    /** 全量列出（小规模博客够用，下拉选择用） */
    @Transactional(readOnly = true)
    public List<UserResponse> listAll() {
        return userRepository.findAll().stream().map(UserResponse::from).toList();
    }

    /** 按 id 查用户 */
    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return UserResponse.from(findOrThrow(id));
    }

    /**
     * 改角色。
     *
     * @param targetId 目标用户
     * @param role     新角色
     * @param operatorId 当前操作的管理员 id
     * @throws IllegalArgumentException 不能改自己的角色
     */
    @Transactional
    public UserResponse changeRole(Long targetId, User.Role role, Long operatorId) {
        if (targetId.equals(operatorId)) {
            // 不能把唯一的管理员降级，否则系统没人能管理
            throw new IllegalArgumentException("不能修改自己的角色");
        }

        User user = findOrThrow(targetId);
        user.setRole(role);
        return UserResponse.from(userRepository.save(user));
    }

    /**
     * 启用 / 禁用用户。
     *
     * <p>同样不能禁用自己 —— 否则操作完立刻失去权限，
     * 连撤销的机会都没有。
     */
    @Transactional
    public UserResponse changeEnabled(Long targetId, boolean enabled, Long operatorId) {
        if (targetId.equals(operatorId)) {
            throw new IllegalArgumentException("不能启用或禁用自己的账号");
        }

        User user = findOrThrow(targetId);
        user.setEnabled(enabled);
        return UserResponse.from(userRepository.save(user));
    }

    /**
     * 删除用户。
     *
     * <p>只允许删「没写过文章」的用户，且不能删自己。
     *
     * <p>为什么要限制：如果用户写了文章，删掉他会让文章变成无主 ——
     * 作者字段指向一个不存在的 id，前端查不到人。
     * 正确做法是先定义「文章怎么办」（跟着删 / 转给别人 / 匿名化），
     * 那是另一个需求，现在不做，宁可报错也不留脏数据。
     */
    @Transactional
    public void delete(Long id, Long operatorId) {
        if (id.equals(operatorId)) {
            throw new IllegalArgumentException("不能删除自己的账号");
        }

        User user = findOrThrow(id);

        // 只拦「这个用户自己的」文章。
        // authorId 为 null 的是 M2 之前的历史数据，无主，不拦。
        long ownArticles = articleRepository.countByAuthorIdAndDeletedAtIsNull(id);
        if (ownArticles > 0) {
            throw new IllegalStateException(
                    "该用户还有 " + ownArticles + " 篇文章，不能直接删除。"
                    + "请先转移或删除这些文章。");
        }

        // 评论同理：删了用户，他的评论会指向一个不存在的 authorId，
        // 前端显示「未知用户」。要么先删评论，要么先转移。
        long ownComments = commentRepository.countByAuthorId(id);
        if (ownComments > 0) {
            throw new IllegalStateException(
                    "该用户还有 " + ownComments + " 条评论，不能直接删除。"
                    + "请先删除这些评论。");
        }

        userRepository.delete(user);
    }

    private User findOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("用户不存在: " + id));
    }
}
