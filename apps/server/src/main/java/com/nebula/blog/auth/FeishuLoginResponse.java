package com.nebula.blog.auth;

/**
 * 飞书回调返回给前端的响应。
 *
 * <h3>为什么回调不直接返回 token</h3>
 *
 * <p>飞书的回调是 <b>302 重定向</b>到前端页面，token 放在 URL query 里
 * 会被浏览器历史、Referer 头、服务端日志全部记录 —— 等于把凭证公开。
 *
 * <p>正确做法是后端用 code 换到 JWT 后，把 token 放进
 * <b>前端页面的一次性跳转参数</b>（或后端下发的临时票据），
 * 前端拿到后立刻存 localStorage 并清掉 URL。
 *
 * <p>这里返回一个结构化对象，Controller 会把它拼成前端 URL 的 query。
 * 实际上更安全的方案是「后端下发一次性 code，前端拿 code 换 token」，
 * 但博客场景下 JWT 本身就是短时效的，简化处理可接受 ——
 * 决策记录在 04-踩坑与决策文档里。
 *
 * @param token    签发给前端的 JWT
 * @param user     登录用户信息
 * @author nebula
 */
public record FeishuLoginResponse(String token, UserResponse user) {}
