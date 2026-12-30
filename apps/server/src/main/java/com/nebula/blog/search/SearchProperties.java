package com.nebula.blog.search;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 搜索模块配置。
 *
 * <p>把外部依赖的地址、模型名、维度都做成配置项，
 * 原因有两个：
 *
 * <ul>
 *   <li>换 embedding 模型要改维度（bge-m3 是 1024，
 *       bge-small-zh 是 512），写死在代码里就得改源码重编译</li>
 *   <li>ES 和 Ollama 可能部署在不同机器，地址会变</li>
 * </ul>
 *
 * <p>对应 application.yml 里的 {@code nebula.search.*}。
 *
 * @param enabled          是否启用搜索增强（false 时退回纯 LIKE 查询）
 * @param esUrl            ES 地址，如 http://localhost:9200
 * @param esUsername       ES 用户名
 * @param esPassword       ES 密码
 * @param esIndex          ES 索引名
 * @param vectorUrl        Ollama 地址，如 http://192.168.1.158:11434
 * @param embeddingModel   embedding 模型名
 * @param vectorDimension  向量维度（bge-m3=1024，bge-small-zh-v1.5=512）
 * @param rrfK             RRF 融合参数，越大越偏向长列表
 * @param vectorTopK       向量检索取前 K 条
 * @param fusion           融合策略：rrf 或 score
 * @param esWeight         分数融合时 ES 的权重
 * @param vectorWeight     分数融合时向量的权重
 * @author nebula
 */
@ConfigurationProperties(prefix = "nebula.search")
public record SearchProperties(
        boolean enabled,
        String esUrl,
        String esUsername,
        String esPassword,
        String esIndex,
        String vectorUrl,
        String embeddingModel,
        int vectorDimension,
        int rrfK,
        int vectorTopK,
        String fusion,
        double esWeight,
        double vectorWeight
) {
    /**
     * 默认值 —— 配置文件里没写全时用这些兜底。
     *
     * <p>为什么要默认值：{@code @ConfigurationProperties} 绑定不到的字段
     * 会是 null/0，直接拿来连 ES 会 NPE。宁可有个能跑的默认值，
     * 再由配置文件覆盖。
     */
    public SearchProperties {
        esUrl = esUrl == null || esUrl.isBlank() ? "http://localhost:9200" : esUrl;
        esIndex = esIndex == null || esIndex.isBlank() ? "nebula-articles" : esIndex;
        vectorUrl = vectorUrl == null || vectorUrl.isBlank() ? "http://localhost:11434" : vectorUrl;
        embeddingModel = embeddingModel == null || embeddingModel.isBlank() ? "bge-m3" : embeddingModel;
        vectorDimension = vectorDimension <= 0 ? 1024 : vectorDimension;
        rrfK = rrfK <= 0 ? 60 : rrfK;
        vectorTopK = vectorTopK <= 0 ? 20 : vectorTopK;
        fusion = fusion == null || fusion.isBlank() ? "score" : fusion;
        esWeight = esWeight <= 0 ? 0.5 : esWeight;
        vectorWeight = vectorWeight <= 0 ? 0.5 : vectorWeight;
    }
}
