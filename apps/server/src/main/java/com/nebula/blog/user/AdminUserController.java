package com.nebula.blog.user;

import com.nebula.blog.auth.RequireAdmin;
import com.nebula.blog.auth.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

/**
 * 管理后台接口 —— 用户管理。
 *
 * <p>所有接口都标注 {@code @RequireAdmin}：
 * 未登录 → 401，已登录但不是管理员 → 403。
 *
 * <p>路径放在 {@code /api/admin} 下，和业务接口分开，
 * 一眼能看出哪些是内部管理功能。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService service;

    public AdminUserController(AdminUserService service) {
        this.service = service;
    }

    /**
     * 用户列表（分页）。
     *
     * @param page 页码，从 0 开始
     * @param size 每页条数，上限 100
     */
    @RequireAdmin
    @GetMapping
    public Page<UserResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);

        return service.list(PageRequest.of(
                safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    /** 单个用户详情 */
    @RequireAdmin
    @GetMapping("/{id}")
    public UserResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    /**
     * 修改角色。
     *
     * <p>body: {@code {"role": "ADMIN"}} 或 {@code {"role": "USER"}}
     */
    @RequireAdmin
    @PutMapping("/{id}/role")
    public UserResponse changeRole(@PathVariable Long id,
                                   @RequestBody RoleRequest req) {
        User.Role role;
        try {
            role = User.Role.valueOf(req.role());
        } catch (NullPointerException | IllegalArgumentException e) {
            throw new IllegalArgumentException("角色必须是 USER 或 ADMIN");
        }
        return service.changeRole(id, role, currentUserId());
    }

    /**
     * 启用 / 禁用。
     *
     * <p>body: {@code {"enabled": false}}
     */
    @RequireAdmin
    @PutMapping("/{id}/enabled")
    public UserResponse changeEnabled(@PathVariable Long id,
                                      @RequestBody EnabledRequest req) {
        return service.changeEnabled(id, req.enabled(), currentUserId());
    }

    /**
     * 删除用户。
     *
     * <p>目前只允许删除「没写过文章」的用户 ——
     * 没有这个检查，删掉用户会让他的文章变成无主孤儿。
     * 要支持删有文章的用户，得先定义「文章怎么办」（删除/转移/匿名），
     * 那是另一个需求。
     *
     * <p>同样不能删自己。
     */
    @RequireAdmin
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (id.equals(currentUserId())) {
            throw new IllegalArgumentException("不能删除自己的账号");
        }
        service.delete(id, currentUserId());
        return ResponseEntity.noContent().build();
    }

    /** 从 SecurityContext 取当前管理员 id */
    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null) {
            throw new IllegalStateException("无法获取当前用户");
        }
        return (Long) auth.getPrincipal();
    }

    /** 修改角色的请求体 */
    public record RoleRequest(String role) {}

    /** 启用/禁用的请求体 */
    public record EnabledRequest(Boolean enabled) {
        public EnabledRequest {
            if (enabled == null) {
                throw new IllegalArgumentException("enabled 不能为空");
            }
        }
    }
}
