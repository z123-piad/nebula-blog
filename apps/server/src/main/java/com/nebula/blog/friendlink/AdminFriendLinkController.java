package com.nebula.blog.friendlink;

import com.nebula.blog.auth.RequireAdmin;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 友链管理接口（管理后台）。
 *
 * <p>全部标注 {@code @RequireAdmin}：未登录 401，已登录非管理员 403。
 * 和 {@code AdminCategoryController} 同一套约定。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/admin/friend-links")
public class AdminFriendLinkController {

    private final FriendLinkService service;

    public AdminFriendLinkController(FriendLinkService service) {
        this.service = service;
    }

    /** 全部友链（含待审核/失联，管理列表用） */
    @RequireAdmin
    @GetMapping
    public List<FriendLinkResponse> list() {
        return service.listAll();
    }

    /** 创建友链（默认 PENDING，即使传了 ACTIVE） */
    @RequireAdmin
    @PostMapping
    public ResponseEntity<FriendLinkResponse> create(@Valid @RequestBody FriendLinkRequest req) {
        FriendLinkResponse created = service.create(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /** 更新友链 */
    @RequireAdmin
    @PutMapping("/{id}")
    public FriendLinkResponse update(@PathVariable Long id,
                                     @Valid @RequestBody FriendLinkRequest req) {
        return service.update(id, req);
    }

    /** 删除友链 */
    @RequireAdmin
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** 审核通过（PENDING → ACTIVE） */
    @RequireAdmin
    @PostMapping("/{id}/approve")
    public FriendLinkResponse approve(@PathVariable Long id) {
        return service.approve(id);
    }

    /** 审核拒绝（PENDING → DISABLED） */
    @RequireAdmin
    @PostMapping("/{id}/reject")
    public FriendLinkResponse reject(@PathVariable Long id) {
        return service.reject(id);
    }
}
