package com.nebula.blog.admin;

/**
 * 数据看板的统计结果。
 *
 * <p>用一个扁平 DTO 而不是嵌套结构，是因为前端只做展示，
 * 嵌套只是让类型定义变复杂。将来要做图表时再拆。
 *
 * <p>字段全部是基本类型，Jackson 直接序列化，不用额外配置。
 *
 * @param userCount      注册用户总数
 * @param articleCount   文章总数（含草稿）
 * @param publishedCount 已发布文章数
 * @param draftCount     草稿数
 * @param commentCount   评论总数（含回复）
 * @param viewCount      全站阅读量总和
 * @param activeUsers    7 天内有登录/评论的活跃用户数（暂为估算）
 * @param topArticles    阅读量最高的 5 篇（已发布）
 * @param recentComments 最新的 5 条评论
 * @param tagCloud       标签及其出现次数，按次数倒序
 *
 * @author nebula
 */
public record DashboardResponse(
        long userCount,
        long articleCount,
        long publishedCount,
        long draftCount,
        long commentCount,
        long viewCount,
        long activeUsers,
        java.util.List<TopArticle> topArticles,
        java.util.List<RecentComment> recentComments,
        java.util.List<TagCount> tagCloud
) {

    /**
     * 阅读量排行项。
     *
     * @param slug       文章 slug（详情页链接用）
     * @param title      标题
     * @param viewCount  阅读量
     * @param publishedAt 发布时间
     */
    public record TopArticle(String slug, String title, long viewCount,
                             java.time.Instant publishedAt) {
    }

    /**
     * 最新评论项。
     *
     * @param id         评论 id
     * @param authorName 评论者昵称（冗余字段，用户改名后历史评论不变）
     * @param content    评论内容（截断到 60 字）
     * @param articleSlug 所属文章 slug
     * @param articleTitle 所属文章标题
     * @param createdAt  发表时间
     */
    public record RecentComment(long id, String authorName, String content,
                                String articleSlug, String articleTitle,
                                java.time.Instant createdAt) {
    }

    /**
     * 标签统计项。
     *
     * @param tag  标签名（逗号分隔的字符串里拆出来的单个标签）
     * @param count 出现次数
     */
    public record TagCount(String tag, long count) {
    }
}
