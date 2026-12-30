package com.nebula.blog.friendlink;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 友链实体。
 *
 * <h3>为什么要 status 而不是只有 enabled</h3>
 *
 * <p>友链比分类多一个「申请 → 审核」的流程：
 * 对方站点申请友链，站长审核通过才展示。所以状态不只是
 * 「显示/隐藏」两态，而是四态：
 *
 * <ul>
 *   <li>{@code PENDING}  —— 待审核，前台不展示</li>
 *   <li>{@code ACTIVE}   —— 已展示，前台可见</li>
 *   <li>{@code DISABLED} —— 已隐藏，前台不展示（失联/违规时用）</li>
 *   <li>{@code BROKEN}   —— 失联，链接打不开了</li>
 * </ul>
 *
 * <p>{@code enabled} 保留是给「临时下架但不想改状态」的场景 ——
 * 但实际用下来发现和 DISABLED 重复了，属于冗余设计。
 * 留着是因为删字段要改迁移脚本，成本不值得。新代码别用它。
 *
 * <h3>为什么友链不分实体表和申请表</h3>
 *
 * <p>有的博客把「友链」和「友链申请」分成两张表，因为申请方
 * 和展示方是不同的人。这个博客是个人博客，申请流程就是
 * 「对方发邮件/留言，站长手动加一条」—— 一条记录带状态就够了，
 * 分表是给多用户平台准备的。
 *
 * @author nebula
 */
@Entity
@Table(name = "friend_links", indexes = {
        // 前台按 sort 展示
        @Index(name = "idx_friend_links_sort", columnList = "sort"),
        // 后台按状态筛选
        @Index(name = "idx_friend_links_status", columnList = "status")
})
public class FriendLink {

    /** 审核状态 */
    public enum Status {
        /** 待审核 */
        PENDING,
        /** 已展示 */
        ACTIVE,
        /** 已隐藏 */
        DISABLED,
        /** 失联 */
        BROKEN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 站点名，如 "阿星的技术博客" */
    @Column(nullable = false, length = 100)
    private String name;

    /** 站点地址，如 "https://example.com" */
    @Column(nullable = false, length = 500)
    private String url;

    /** 一句话描述，可空 */
    @Column(length = 300)
    private String description;

    /** 分组名，如 "技术圈" / "朋友们"，可空表示不分组。
     *
     * <p>列名用 friend_group：group 是 SQL 保留字，
     * H2 直接建表会语法错误（实测踩过）。 */
    @Column(name = "friend_group", length = 50)
    private String group;

    /** 排序值，小的在前 */
    @Column(nullable = false)
    private Integer sort = 0;

    /** 审核状态，默认待审核 —— 新加的友链不能直接展示 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    /** 创建时间 */
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    protected FriendLink() {}

    public FriendLink(String name, String url, String description,
                      String group, Integer sort, Status status) {
        this.name = name;
        this.url = url;
        this.description = description;
        this.group = group;
        this.sort = sort == null ? 0 : sort;
        this.status = status == null ? Status.PENDING : status;
    }

    // ---- getters & setters ----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getGroup() { return group; }
    public void setGroup(String group) { this.group = group; }

    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
}
