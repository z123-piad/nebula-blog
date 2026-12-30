package com.nebula.blog.admin;

import com.nebula.blog.auth.RequireAdmin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理后台接口 —— 数据看板。
 *
 * <p>路径放在 {@code /api/admin} 下，和业务接口分开，
 * 一眼能看出哪些是内部管理功能。
 *
 * <p>所有接口都标注 {@code @RequireAdmin}：
 * 未登录 → 401，已登录但不是管理员 → 403。
 *
 * <p>只读接口，不写数据，所以没有 POST/PUT/DELETE。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

    private final DashboardService service;

    public AdminDashboardController(DashboardService service) {
        this.service = service;
    }

    /**
     * 看板汇总数据。
     *
     * <p>一次请求返回全部统计指标 —— 看板页面要同时展示
     * 用户数、文章数、评论数、阅读量、排行、标签云，
     * 分成多个接口会让首屏多好几个往返。
     */
    @RequireAdmin
    @GetMapping
    public DashboardResponse dashboard() {
        return service.build();
    }
}
