package com.nebula.blog.auth;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * 认证模块配置类。
 *
 * <p>主要作用是 {@code @EnableConfigurationProperties} ——
 * 让 {@link FeishuProperties} 能被绑定到 {@code nebula.feishu.*} 配置。
 *
 * <p>{@code @ComponentScan} 同 SearchConfig，是显式声明模块边界，
 * 实际上主应用类已经扫了全包。
 *
 * @author nebula
 */
@Configuration
@EnableConfigurationProperties(FeishuProperties.class)
@ComponentScan
public class AuthConfig {
}
