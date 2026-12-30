package com.nebula.blog.search;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * 搜索模块配置类。
 *
 * <p>两件事：
 * <ul>
 *   <li>{@code @EnableConfigurationProperties} 让 {@link SearchProperties}
 *       能被绑定（{@code @ConfigurationProperties} 的类必须注册到容器）</li>
 *   <li>{@code @ComponentScan} 扫描 search 包下的
 *       {@code @Component}/{@code @Service}</li>
 * </ul>
 *
 * <p>其实主应用类上的 {@code @SpringBootApplication} 已经会扫
 * {@code com.nebula.blog} 全包，这里的 {@code @ComponentScan}
 * 是冗余的。留着是为了**显式声明模块边界** —— 看到这个类就知道
 * search 是一个独立模块，将来真要按 Spring Modulith 拆包时，
 * 只需要把这里改成不扫别的包。
 *
 * @author nebula
 */
@Configuration
@EnableConfigurationProperties(SearchProperties.class)
@ComponentScan
public class SearchConfig {
}
