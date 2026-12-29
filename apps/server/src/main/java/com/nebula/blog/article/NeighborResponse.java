package com.nebula.blog.article;

/**
 * 邻近文章响应。
 *
 * <p>单独成文件而不是作为 Controller 的内部 record，
 * 因为 Service 也要用这个类型 —— 嵌套在 Controller 里会让
 * Service 依赖 Controller，违反分层方向（Controller → Service → Repository）。
 *
 * @param prev 上一篇（时间更早），没有则为 null
 * @param next 下一篇（时间更晚），没有则为 null
 */
public record NeighborResponse(ArticleResponse prev, ArticleResponse next) {}
