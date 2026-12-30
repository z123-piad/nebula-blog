package com.nebula.blog.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 用户仓储。
 *
 * <p>只暴露登录和用户管理真正需要的查询。
 *
 * @author nebula
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    /** 按登录名查找（登录时用） */
    Optional<User> findByUsername(String username);

    /** 登录名是否已存在（注册时校验） */
    boolean existsByUsername(String username);

    /** 邮箱是否已存在（注册时校验，邮箱可空所以要单独判断） */
    boolean existsByEmail(String email);

    /** 只找启用的用户（登录时用，禁用用户不能登录） */
    Optional<User> findByUsernameAndEnabled(String username, boolean enabled);

    /** 按飞书 user_id 查找（飞书登录时用） */
    Optional<User> findByFeishuUserId(String feishuUserId);
}
