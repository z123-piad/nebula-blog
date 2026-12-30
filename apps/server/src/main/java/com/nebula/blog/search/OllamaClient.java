package com.nebula.blog.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/**
 * Ollama embedding 客户端。
 *
 * <h3>为什么调 Ollama 而不是自建模型服务</h3>
 *
 * <p>Ollama 一个二进制就把「下载模型 + 起 HTTP 服务 + 批量推理」
 * 全包了，而且暴露的是标准 REST 接口。自己用 llama.cpp +
 * FastAPI 搭一套，能学到的东西多一点，但要多维护一个服务。
 *
 * <p>这里选 Ollama 的实际理由是：它在局域网另一台 Windows 机器上，
 * 后端只是**调用方**，用不用它对我们透明 —— 只要能 POST
 * {@code /api/embed} 拿到向量，换成任意 embedding 服务都行。
 *
 * <h3>失败策略</h3>
 *
 * <p>和 {@link EsClient} 一样：任何异常都吞掉返回 null，
 * 由上层决定降级。向量服务挂了不应该让搜索接口 500。
 *
 * @author nebula
 */
@Component
public class OllamaClient {

    private static final Logger log = LoggerFactory.getLogger(OllamaClient.class);

    private final SearchProperties props;
    private final ObjectMapper mapper;
    private final HttpClient http;

    public OllamaClient(SearchProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /**
     * 批量算 embedding。
     *
     * <p>Ollama 的 {@code /api/embed} 支持 {@code input} 传数组，
     * 一次请求算多个向量。一篇标题 + 摘要 + 正文各算一次，
     * 就是 3 次网络往返；批量传是 1 次。
     *
     * @param texts 待编码文本，每个元素是一个句子/段落
     * @return 和输入等长的向量列表，失败返回 null
     */
    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        try {
            ObjectNode body = mapper.createObjectNode();
            body.put("model", props.embeddingModel());
            ArrayNode arr = body.putArray("input");
            for (String t : texts) {
                arr.add(t == null ? "" : t);
            }

            HttpRequest req = HttpRequest.newBuilder(
                            URI.create(props.vectorUrl() + "/api/embed"))
                    .timeout(Duration.ofSeconds(60)) // 首次调用要加载模型，给足时间
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 300) {
                log.error("[Ollama] embed 失败 status={} body={}", resp.statusCode(), resp.body());
                return null;
            }

            JsonNode root = mapper.readTree(resp.body());
            JsonNode embs = root.path("embeddings");
            if (!embs.isArray() || embs.size() != texts.size()) {
                log.error("[Ollama] 返回向量数 {} 与输入 {} 不符", embs.size(), texts.size());
                return null;
            }

            java.util.ArrayList<float[]> out = new java.util.ArrayList<>();
            for (JsonNode e : embs) {
                float[] v = new float[e.size()];
                for (int i = 0; i < e.size(); i++) {
                    v[i] = (float) e.get(i).asDouble();
                }
                out.add(v);
            }
            return out;
        } catch (Exception e) {
            log.error("[Ollama] embed 异常: {}", e.toString());
            return null;
        }
    }

    /** 单条编码的便捷方法 */
    public float[] embedOne(String text) {
        List<float[]> r = embed(List.of(text == null ? "" : text));
        return (r == null || r.isEmpty()) ? null : r.get(0);
    }

    /** 服务是否可达（健康检查 / 降级判断用） */
    public boolean ping() {
        try {
            HttpRequest req = HttpRequest.newBuilder(
                            URI.create(props.vectorUrl() + "/api/tags"))
                    .timeout(Duration.ofSeconds(3))
                    .GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() < 300;
        } catch (Exception e) {
            return false;
        }
    }
}
