package com.nebula.blog.friendlink;

import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 友链接口（前台，匿名可访问）。
 *
 * <p>只返回已展示（ACTIVE）的友链 —— 待审核/失联的是后台数据。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/friend-links")
public class FriendLinkController {

    private final FriendLinkService service;

    public FriendLinkController(FriendLinkService service) {
        this.service = service;
    }

    /** 前台友链列表（已展示状态） */
    @GetMapping
    public List<FriendLinkResponse> list() {
        return service.listPublic();
    }
}
