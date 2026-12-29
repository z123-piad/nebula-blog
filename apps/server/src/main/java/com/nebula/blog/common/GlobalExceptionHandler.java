package com.nebula.blog.common;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * 全局异常处理。
 *
 * <p>目标：任何异常都不会把堆栈直接甩给前端。
 * 统一返回 {@code {timestamp, status, error, message, path}} 结构，
 * 前端拿到的永远是可解析的 JSON，而不是 Spring 默认的 Whitelabel 错误页。
 *
 * @author nebula
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 业务异常 → 404。
     */
    @ExceptionHandler(com.nebula.blog.article.ArticleNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(RuntimeException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), null);
    }

    /**
     * slug 冲突 → 409 Conflict。
     */
    @ExceptionHandler(com.nebula.blog.article.SlugConflictException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(RuntimeException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), null);
    }

    /**
     * 参数校验失败 → 400，并把每个字段的错误信息列出来。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new HashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(f -> fieldErrors.put(f.getField(), f.getDefaultMessage()));
        return build(HttpStatus.BAD_REQUEST, "参数校验失败", fieldErrors);
    }

    /**
     * 其他未预期的异常 → 500。
     *
     * <p>注意：这里故意不返回堆栈。生产环境把堆栈给前端等于泄露内部结构。
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneric(Exception ex) {
        // 记录日志，但不把细节返回给客户端
        ex.printStackTrace();
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "服务器内部错误", null);
    }

    private ResponseEntity<Map<String, Object>> build(HttpStatus status,
                                                      String message,
                                                      Map<String, String> details) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        if (details != null && !details.isEmpty()) {
            body.put("details", details);
        }
        return ResponseEntity.status(status).body(body);
    }
}
