package com.nebula.blog.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Elasticsearch REST 客户端。
 *
 * <h3>为什么不用 Spring Data Elasticsearch</h3>
 *
 * <p>Spring Data ES 要求和 ES 版本严格对齐（ES 8.12 对应
 * spring-data-elasticsearch 5.4.x），而且要引入一整套
 * Repository 抽象、mapping 注解、索引自动管理。
 *
 * <p>我们只做四件事：建索引、写文档、删文档、搜文档。
 * 用 JDK 自带的 {@link HttpClient} 加 Jackson 直接发 REST 请求，
 * 依赖少一个是一个，而且「发了什么 JSON」完全可见，
 * 调试时不用猜框架在背后做了什么。
 *
 * <h3>失败策略</h3>
 *
 * <p>所有方法都 catch 掉异常并返回「失败」的结果，
 * 而不是向上抛。原因是 ES 是**可选**的增强依赖：
 * ES 挂了搜索应该退回 LIKE，不应该让整个搜索接口 500。
 * 这是 M4 要练的「服务降级」。
 *
 * @author nebula
 */
@Component
public class EsClient {

    private static final Logger log = LoggerFactory.getLogger(EsClient.class);

    private final SearchProperties props;
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final String authHeader;

    public EsClient(SearchProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        // ES 的 Basic 认证头，只算一次
        String raw = (props.esUsername() == null ? "" : props.esUsername())
                + ":" + (props.esPassword() == null ? "" : props.esPassword());
        this.authHeader = "Basic " + Base64.getEncoder()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 建索引（带 ik 分词的 mapping）。已存在则跳过。
     *
     * <p>mapping 里三个字段都用 {@code ik_max_word} 索引、
     * {@code ik_smart} 搜索。为什么不对称：
     * 写入时用细粒度分词（「虚拟线程」也切出「虚拟」「线程」），
     * 搜索时用粗粒度分词（「虚拟线程」当一个词），
     * 这样既提高召回又不损失精度。
     *
     * @return true 表示成功（或已存在），false 表示失败
     */
    public boolean ensureIndex() {
        try {
            // HEAD 请求看索引在不在
            HttpRequest head = build("/" + props.esIndex())
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .build();
            HttpResponse<String> headResp = http.send(head, HttpResponse.BodyHandlers.ofString());
            if (headResp.statusCode() == 200) {
                log.info("[ES] 索引 {} 已存在", props.esIndex());
                return true;
            }

            ObjectNode mapping = mapper.createObjectNode();
            ObjectNode propsNode = mapping.putObject("properties");
            for (String field : List.of("title", "summary", "content", "tags")) {
                propsNode.putObject(field)
                        .put("type", "text")
                        .put("analyzer", "ik_max_word")
                        .put("search_analyzer", "ik_smart");
            }
            // 草稿/发布状态，用来过滤掉草稿
            propsNode.putObject("status").put("type", "keyword");
            propsNode.putObject("slug").put("type", "keyword");
            propsNode.putObject("publishedAt").put("type", "date");

            ObjectNode body = mapper.createObjectNode();
            body.putObject("settings")
                    .put("number_of_shards", 1)
                    .put("number_of_replicas", 0); // 单机开发不需要副本
            body.set("mappings", mapping);

            HttpRequest put = build("/" + props.esIndex())
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();
            HttpResponse<String> resp = http.send(put, HttpResponse.BodyHandlers.ofString());
            boolean ok = resp.statusCode() < 300;
            if (ok) {
                log.info("[ES] 索引 {} 创建成功", props.esIndex());
            } else {
                log.error("[ES] 建索引失败 status={} body={}", resp.statusCode(), resp.body());
            }
            return ok;
        } catch (Exception e) {
            log.error("[ES] ensureIndex 异常: {}", e.toString());
            return false;
        }
    }

    /**
     * 写入/更新一篇文章的索引。
     *
     * @param id        文档 id（用文章 id，天然唯一）
     * @param title     标题
     * @param summary   摘要
     * @param content   正文
     * @param tags      标签
     * @param status    状态
     * @param slug      slug
     * @param publishedAt 发布时间（ISO-8601）
     * @return true 成功
     */
    public boolean indexArticle(long id, String title, String summary, String content,
                                String tags, String status, String slug, String publishedAt) {
        try {
            ObjectNode doc = mapper.createObjectNode();
            doc.put("title", nz(title));
            doc.put("summary", nz(summary));
            doc.put("content", nz(content));
            doc.put("tags", nz(tags));
            doc.put("status", nz(status));
            doc.put("slug", nz(slug));
            doc.put("publishedAt", nz(publishedAt));

            HttpRequest req = build("/" + props.esIndex() + "/_doc/" + id)
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(doc.toString()))
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            boolean ok = resp.statusCode() < 300;
            if (!ok) {
                log.error("[ES] 索引文章 {} 失败 status={} body={}", id, resp.statusCode(), resp.body());
            }
            return ok;
        } catch (Exception e) {
            log.error("[ES] indexArticle {} 异常: {}", id, e.toString());
            return false;
        }
    }

    /**
     * 从索引删除一篇文章（删文章时调用）。
     *
     * <p>404 也算成功 —— 文章本来就不在索引里，结果是一样的。
     */
    public boolean deleteArticle(long id) {
        try {
            HttpRequest req = build("/" + props.esIndex() + "/_doc/" + id)
                    .DELETE()
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() < 300 || resp.statusCode() == 404;
        } catch (Exception e) {
            log.error("[ES] deleteArticle {} 异常: {}", id, e.toString());
            return false;
        }
    }

    /**
     * 全文检索（只要 id）。
     *
     * @param keyword  查询词
     * @param size     取前多少条
     * @return 命中的文档 id 列表（按相关度降序），失败返回空列表
     */
    public List<Long> search(String keyword, int size) {
        return searchWithScore(keyword, size).stream().map(Scored::id).toList();
    }

    /** 带分数的检索结果 */
    public record Scored(long id, double score) {
    }

    /**
     * 全文检索，带 BM25 分数。
     *
     * <p>为什么需要分数：RRF 只用排名，但在两路结果高度重合时
     * 排名几乎没信息量。带分数后可以做加权融合。
     *
     * @param keyword 查询词
     * @param size    取前多少条
     * @return 按分数降序的 id + 分数，失败返回空列表
     */
    public List<Scored> searchWithScore(String keyword, int size) {
        try {
            ObjectNode body = mapper.createObjectNode();
            ObjectNode mm = body.putObject("query").putObject("multi_match");
            mm.put("query", keyword);
            mm.putArray("fields")
                    .add("title^5")      // 标题权重最高
                    .add("summary^3")    // 摘要次之
                    .add("content");     // 正文最低
            mm.put("type", "most_fields");
            mm.put("operator", "or");

            // 草稿不进搜索结果
            body.putObject("post_filter").putObject("term").put("status", "PUBLISHED");
            body.put("size", size);
            body.put("_source", false); // 只要 id，正文由 DB 取

            HttpRequest req = build("/" + props.esIndex() + "/_search")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 300) {
                log.error("[ES] 搜索失败 status={} body={}", resp.statusCode(), resp.body());
                return List.of();
            }

            JsonNode root = mapper.readTree(resp.body());
            JsonNode hits = root.path("hits").path("hits");
            java.util.ArrayList<Scored> out = new java.util.ArrayList<>();
            for (JsonNode h : hits) {
                out.add(new Scored(h.path("_id").asLong(), h.path("_score").asDouble()));
            }
            return out;
        } catch (Exception e) {
            log.error("[ES] search 异常: {}", e.toString());
            return List.of();
        }
    }

    /** 索引是否可连通（健康检查用） */
    public boolean ping() {
        try {
            HttpRequest req = build("/_cluster/health").GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() < 300;
        } catch (Exception e) {
            return false;
        }
    }

    private HttpRequest.Builder build(String path) {
        return HttpRequest.newBuilder(URI.create(props.esUrl() + path))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", authHeader);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
