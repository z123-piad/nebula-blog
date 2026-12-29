package com.nebula.blog.auth;

/**
 * 认证失败异常。
 *
 * <p>故意用一个专门的类而不是直接抛 RuntimeException，
 * 这样全局异常处理器可以精确匹配并返回 401。
 *
 * @author nebula
 */
public class AuthException extends RuntimeException {

    public AuthException(String message) {
        super(message);
    }
}
