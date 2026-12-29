package com.nebula.blog.user;

/**
 * 用户名或邮箱已存在。
 *
 * <p>为什么单独一个类而不是复用 {@code AuthException}：
 * 注册时「用户名已存在」是 <b>409 Conflict</b>（资源冲突），
 * 而登录失败是 <b>401 Unauthorized</b>（认证失败）。
 * 前端对这两者的处理不同：409 要提示用户换一个名字，
 * 401 要跳登录页。混在一起前端就没法区分了。
 *
 * <p>注册流程里的「用户不存在/密码错误」仍然走 AuthException，
 * 因为那确实是认证失败。
 *
 * @author nebula
 */
public class DuplicateUserException extends RuntimeException {

    public DuplicateUserException(String message) {
        super(message);
    }
}
