package com.nebula.blog.common;

import com.nebula.blog.article.ArticleNotFoundException;
import com.nebula.blog.article.SlugConflictException;
import com.nebula.blog.auth.AuthException;
import com.nebula.blog.auth.FeishuAuthException;
import com.nebula.blog.auth.ForbiddenException;
import com.nebula.blog.category.CategoryNotFoundException;
import com.nebula.blog.category.CategorySlugConflictException;
import com.nebula.blog.comment.CommentNotFoundException;
import com.nebula.blog.friendlink.FriendLinkNotFoundException;
import com.nebula.blog.user.DuplicateUserException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局异常处理。
 *
 * <h3>为什么需要它</h3>
 *
 * <p>如果不处理，Spring 默认返回 Whitelabel 错误页（HTML），
 * 前端拿到 HTML 没法解析。统一处理后，所有错误都是同一个 JSON 结构，
 * 前端只需要写一套错误处理。
 *
 * <h3>状态码映射的逻辑</h3>
 *
 * <p>不是「异常类型 → 状态码」的简单映射，而是要考虑前端怎么用：
 * <ul>
 *   <li>401 → 前端跳登录页</li>
 *   <li>403 → 前端提示「无权限」，不跳登录（已经登录了）</li>
 *   <li>404 → 显示「不存在」页面</li>
 *   <li>409 → 提示「已存在」，让用户改</li>
 *   <li>400 → 显示字段级错误，让用户改表单</li>
 * </ul>
 *
 * <h3>为什么不返回堆栈</h3>
 *
 * <p>生产环境把堆栈给客户端等于泄露内部结构（类名、路径、依赖版本）。
 * 真出问题看服务端日志。
 *
 * @author nebula
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(com.nebula.blog.cache.RequestGuard.Rejected.class)
    public ResponseEntity<?> guard(com.nebula.blog.cache.RequestGuard.Rejected e) {
        var response = ResponseEntity.status(e.status).header("Cache-Control", "no-store");
        if (e.retry>0) response.header("Retry-After", String.valueOf(e.retry));
        return response.body(java.util.Map.of("message",e.getMessage(),"challengeRequired",e.status==428));
    }


    /**
     * 业务异常的统一错误格式。
     *
     * <p>用 LinkedHashMap 而不是 record，因为要按固定顺序输出字段，
     * 方便前端和测试断言。
     */
    private static Map<String, Object> errorBody(int status, String error, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status);
        body.put("error", error);
        body.put("message", message);
        return body;
    }

    /** 用户名 / 邮箱已存在 → 409 */
    @ExceptionHandler(DuplicateUserException.class)
    public ResponseEntity<Map<String, Object>> handleDuplicateUser(DuplicateUserException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(errorBody(409, "Conflict", e.getMessage()));
    }

    /** 未登录 / 登录态失效 → 401 */
    @ExceptionHandler(AuthException.class)
    public ResponseEntity<Map<String, Object>> handleAuth(AuthException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(errorBody(401, "Unauthorized", e.getMessage()));
    }

    /** 权限不足 → 403 */
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Map<String, Object>> handleForbidden(ForbiddenException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(errorBody(403, "Forbidden", e.getMessage()));
    }

    /**
     * 飞书 OAuth 登录失败 → 用异常自带的状态码。
     *
     * <p>不固定 401：飞书登录失败有多种情况，语义不同：
     * <ul>
     *   <li>400 —— state/code 缺失或无效，用户该重试</li>
     *   <li>403 —— 账号被禁用，用户该联系管理员</li>
     *   <li>501 —— 飞书登录未配置，管理员该去配环境变量</li>
     *   <li>502 —— 飞书服务不可用，稍后重试</li>
     * </ul>
     * 固定返回 401 会让前端误判成「登录态失效」而跳登录页循环。
     */
    @ExceptionHandler(FeishuAuthException.class)
    public ResponseEntity<Map<String, Object>> handleFeishu(FeishuAuthException e) {
        HttpStatus status = HttpStatus.resolve(e.getHttpStatus());
        if (status == null) status = HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(status)
                .body(errorBody(status.value(), status.getReasonPhrase(), e.getMessage()));
    }

    /** 资源不存在 → 404 */
    @ExceptionHandler(ArticleNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(ArticleNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(errorBody(404, "Not Found", e.getMessage()));
    }

    /** 分类不存在 → 404 */
    @ExceptionHandler(CategoryNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleCategoryNotFound(CategoryNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(errorBody(404, "Not Found", e.getMessage()));
    }

    /** 友链不存在 → 404 */
    @ExceptionHandler(FriendLinkNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleFriendLinkNotFound(FriendLinkNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(errorBody(404, "Not Found", e.getMessage()));
    }

    /** 分类 slug 冲突 → 409 */
    @ExceptionHandler(CategorySlugConflictException.class)
    public ResponseEntity<Map<String, Object>> handleCategoryConflict(CategorySlugConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(errorBody(409, "Conflict", e.getMessage()));
    }

    /** 评论不存在 → 404 */
    @ExceptionHandler(CommentNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleCommentNotFound(CommentNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(errorBody(404, "Not Found", e.getMessage()));
    }

    /** slug 冲突 → 409 */
    @ExceptionHandler(SlugConflictException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(SlugConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(errorBody(409, "Conflict", e.getMessage()));
    }

    /**
     * 参数校验失败 → 400 + 字段级错误。
     *
     * <p>MethodArgumentNotValidException 里有每个字段的具体错误，
     * 抽出来放到 details 里，前端可以直接标红对应的输入框。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(
            MethodArgumentNotValidException e) {

        Map<String, String> details = new LinkedHashMap<>();
        for (FieldError fe : e.getBindingResult().getFieldErrors()) {
            // 同一个字段多个错误时，只保留第一个
            details.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }

        Map<String, Object> body = errorBody(400, "Bad Request", "参数校验失败");
        body.put("details", details);
        return ResponseEntity.badRequest().body(body);
    }

    /** 业务里手动抛的 IllegalArgumentException → 400 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArg(IllegalArgumentException e) {
        return ResponseEntity.badRequest()
                .body(errorBody(400, "Bad Request", e.getMessage()));
    }

    /**
     * 业务里手动抛的 IllegalStateException → 400。
     *
     * <p>这里有点反直觉：{@code IllegalStateException} 通常意味着
     * 「程序状态不对」，应该是 500。但我们故意用它表达
     * 「当前状态下不允许这个操作」—— 比如「该用户还有文章，不能删」。
     *
     * <p>为什么不新建一个异常类：语义上确实就是「状态不满足」，
     * 而且这类判断分散在几个 service 里，每个都新建类会让异常体系膨胀。
     * 代价是万一哪天真抛了个意外的 IllegalStateException，
     * 会被当成 400 返回给用户 —— 日志里有堆栈，能查。
     *
     * <p>如果以后发现误报多了，就改成自定义的 {@code StateException}。
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalState(IllegalStateException e) {
        return ResponseEntity.badRequest()
                .body(errorBody(400, "Bad Request", e.getMessage()));
    }

    /**
     * 兜底：没预料到的异常 → 500。
     *
     * <p><b>故意不返回 e.getMessage()</b> —— 未知异常的 message
     * 可能包含内部信息（SQL、类名、路径）。只返回通用提示，
     * 具体原因看服务端日志。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneric(Exception e) {
        // 打日志，但不返回给客户端
        e.printStackTrace();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(errorBody(500, "Internal Server Error", "服务器内部错误"));
    }
}
