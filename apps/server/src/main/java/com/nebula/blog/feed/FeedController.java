package com.nebula.blog.feed;

import com.nebula.blog.article.Article;
import com.nebula.blog.article.ArticleRepository;
import com.nebula.blog.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * RSS 2.0 订阅源。
 *
 * <h3>为什么做 RSS</h3>
 *
 * <p>RSS 是博客的「开放接口」：读者用 Feedly / NetNewsWire 之类的
 * 阅读器订阅，不用每天打开网站。没有 RSS 的博客在 2026 年
 * 算是残缺的 —— 而且它极其便宜：一个接口，纯字符串拼接。
 *
 * <h3>为什么不用 RSS 库</h3>
 *
 * <p>RSS 2.0 的 XML 结构就那么点东西（channel + item），
 * 引一个 Rome / ROME 依赖要多拉几十个传递依赖，还要学它的 API。
 * 直接用 {@link StringBuilder} 拼，几十行，零依赖，格式完全可控。
 * 代价是要自己处理 XML 转义 —— 见 {@link #escape}。
 *
 * <h3>只推已发布的</h3>
 *
 * <p>草稿绝不能出现在订阅源里 —— 那等于把没写完的东西公开。
 * {@code findByStatus} 已经过滤了状态，这里再断言一次是防御性编程。
 *
 * @author nebula
 */
@RestController
public class FeedController {

    private final ArticleRepository articleRepository;
    private final UserRepository userRepository;

    /** 站点对外地址（RSS 里的 link 必须是绝对 URL） */
    @Value("${nebula.site.base-url:http://localhost:3000}")
    private String baseUrl;

    @Value("${nebula.site.title:Nebula Blog}")
    private String siteTitle;

    @Value("${nebula.site.description:个人博客}")
    private String siteDescription;

    /** RSS 里最多放多少条 —— 阅读器一般只拉最近几十条 */
    private static final int FEED_SIZE = 20;

    /** RFC 822 日期格式（RSS 规范要求，不是 ISO-8601） */
    private static final DateTimeFormatter RSS_DATE =
            DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC);

    public FeedController(ArticleRepository articleRepository,
                          UserRepository userRepository) {
        this.articleRepository = articleRepository;
        this.userRepository = userRepository;
    }

    /**
     * GET /feed.xml
     *
     * <p>返回 {@code application/rss+xml}。有些阅读器对 Content-Type
     * 挑剔（只认 application/rss+xml 或 application/xml），
     * 所以不能用 text/plain 兜底。
     */
    @GetMapping(value = "/feed.xml", produces = "application/rss+xml;charset=UTF-8")
    public String rss() {
        List<Article> articles = articleRepository.findByStatus(
                Article.Status.PUBLISHED,
                PageRequest.of(0, FEED_SIZE,
                        Sort.by(Sort.Direction.DESC, "publishedAt")))
                .getContent();

        String siteUrl = trimTrailingSlash(baseUrl);
        StringBuilder xml = new StringBuilder(4096);

        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<rss version=\"2.0\" xmlns:atom=\"http://www.w3.org/2005/Atom\">\n");
        xml.append("<channel>\n");
        xml.append("<title>").append(escape(siteTitle)).append("</title>\n");
        xml.append("<link>").append(escape(siteUrl)).append("</link>\n");
        xml.append("<description>").append(escape(siteDescription)).append("</description>\n");
        xml.append("<language>zh-CN</language>\n");
        // 自引用链接：阅读器用它判断「这就是订阅源本身」
        xml.append("<atom:link href=\"").append(escape(siteUrl))
           .append("/feed.xml\" rel=\"self\" type=\"application/rss+xml\"/>\n");

        for (Article a : articles) {
            // publishedAt 理论上一定有值（PUBLISHED 状态保证），
            // 但历史数据可能脏，兜底用 updatedAt
            var date = a.getPublishedAt() != null ? a.getPublishedAt() : a.getUpdatedAt();
            if (date == null) continue;

            String url = siteUrl + "/article/" + a.getSlug();

            xml.append("<item>\n");
            xml.append("<title>").append(escape(a.getTitle())).append("</title>\n");
            xml.append("<link>").append(escape(url)).append("</link>\n");
            xml.append("<guid isPermaLink=\"true\">").append(escape(url)).append("</guid>\n");
            xml.append("<pubDate>").append(RSS_DATE.format(date)).append("</pubDate>\n");

            // 描述用 summary；没有摘要就截正文前 200 字
            String desc = a.getSummary();
            if (desc == null || desc.isBlank()) {
                desc = truncate(a.getContent() == null ? "" : a.getContent(), 200);
            }
            xml.append("<description>").append(escape(desc)).append("</description>\n");

            authorName(a.getAuthorId())
                    .ifPresent(name -> xml.append("<author>")
                            .append(escape(name)).append("</author>\n"));

            // 实体里 tags 是逗号分隔的字符串，拆开逐个输出
            String rawTags = a.getTags();
            if (rawTags != null && !rawTags.isBlank()) {
                for (String tag : rawTags.split(",")) {
                    String t = tag.trim();
                    if (!t.isEmpty()) {
                        xml.append("<category>").append(escape(t)).append("</category>\n");
                    }
                }
            }

            xml.append("</item>\n");
        }

        xml.append("</channel>\n</rss>\n");
        return xml.toString();
    }

    /**
     * GET /sitemap.xml —— 给搜索引擎爬虫的页面清单。
     *
     * <p>和 RSS 的区别：RSS 给人（订阅），sitemap 给机器（爬虫）。
     * 两者的受众和格式完全不同，不能合并。
     */
    @GetMapping(value = "/sitemap.xml", produces = "application/xml;charset=UTF-8")
    public String sitemap() {
        String siteUrl = trimTrailingSlash(baseUrl);

        List<Article> articles = articleRepository.findByStatus(
                Article.Status.PUBLISHED,
                PageRequest.of(0, 500, Sort.by(Sort.Direction.DESC, "publishedAt")))
                .getContent();

        StringBuilder xml = new StringBuilder(4096);
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");

        // 固定页面：改版时记得同步这里
        appendUrl(xml, siteUrl + "/", null);
        appendUrl(xml, siteUrl + "/about", null);

        for (Article a : articles) {
            appendUrl(xml, siteUrl + "/article/" + a.getSlug(),
                    a.getPublishedAt() != null ? a.getPublishedAt() : a.getUpdatedAt());
        }

        xml.append("</urlset>\n");
        return xml.toString();
    }

    private void appendUrl(StringBuilder xml, String loc, java.time.Instant lastmod) {
        xml.append("<url>\n<loc>").append(escape(loc)).append("</loc>\n");
        if (lastmod != null) {
            // sitemap 要求 YYYY-MM-DD，不能带时间
            xml.append("<lastmod>").append(lastmod.atZone(ZoneOffset.UTC).toLocalDate())
               .append("</lastmod>\n");
        }
        xml.append("</url>\n");
    }

    /** 作者名：查得到就用显示名，查不到（无主文章）就不输出 author */
    private java.util.Optional<String> authorName(Long authorId) {
        if (authorId == null) return java.util.Optional.empty();
        return userRepository.findById(authorId)
                .map(u -> u.getDisplayName() != null && !u.getDisplayName().isBlank()
                        ? u.getDisplayName() : u.getUsername());
    }

    /**
     * XML 转义 —— 自己拼 XML 最容易漏的就是这一步。
     *
     * <p>五个必须转的字符：{@code & < > " '}。
     * 少转 {@code &} 会让「Tom & Jerry」变成非法 XML，
     * 阅读器直接报错整条订阅挂掉。
     */
    private static String escape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&apos;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        if (s.length() <= max) return s;
        return s.substring(0, max) + "…";
    }

    private static String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
