package com.nebula.blog.search;

import java.util.*;

/**
 * RRF（Reciprocal Rank Fusion）融合排序。
 *
 * <h3>问题是什么</h3>
 *
 * <p>我们有两路检索结果：
 *
 * <ul>
 *   <li>ES 的 BM25 分数 —— 范围 0~∞，取决于词频和文档长度，
 *       不同查询之间不可比</li>
 *   <li>余弦相似度 —— 范围 -1~1，和 BM25 完全不是一个量纲</li>
 * </ul>
 *
 * <p>直接把两者的分数加权相加是错的：BM25 打 12 分、余弦打 0.8 分，
 * 谁大谁小毫无意义，权重也没法调。
 *
 * <h3>RRF 的思路</h3>
 *
 * <p>不看分数，只看**排名**。每篇文档的融合分是：
 *
 * <pre>
 *   score(doc) = Σ  1 / (k + rank_i(doc))
 * </pre>
 *
 * <p>其中 {@code rank_i} 是文档在第 i 路结果里的名次（从 1 开始），
 * {@code k} 是平滑常数（典型值 60）。
 *
 * <p>直觉：在两路里都排前面的文档得分高；只在一路里排第一、
 * 另一路垫底的文档得分中等；两路都没进的文档得 0。
 *
 * <p>好处是**完全不用调权重**，也不受分数量纲影响 ——
 * 这是它被 Elasticsearch、Weaviate、Vespa 等广泛采用的原因。
 *
 * <h3>k 的作用</h3>
 *
 * <p>{@code k} 越大，排名靠前的优势越小（曲线越平）。
 * {@code k=60} 是原始论文推荐值，意味着第 1 名和第 2 名的差距
 * 是 1/61 vs 1/62，比较温和；{@code k=1} 时第 1 名 1/2、
 * 第 2 名 1/3，头部权重极大。
 *
 * @author nebula
 */
public final class RrfFusion {

    private RrfFusion() {
        // 工具类，不允许实例化
    }

    /**
     * 融合多路排名。
     *
     * @param k         RRF 平滑常数
     * @param rankings  每一路的排序结果（顺序即名次，从 0 开始对应 rank 1）
     * @return 融合后的文档 id 列表，分数降序
     */
    public static List<Long> fuse(int k, List<? extends List<Long>> rankings) {
        Map<Long, Double> scores = new HashMap<>();
        for (List<Long> ranking : rankings) {
            for (int i = 0; i < ranking.size(); i++) {
                // i 是 0-based 下标，rank = i+1
                scores.merge(ranking.get(i), 1.0 / (k + i + 1), Double::sum);
            }
        }
        // 分数降序；分数相同按 id 升序，保证结果稳定可测
        return scores.entrySet().stream()
                .sorted((a, b) -> {
                    int cmp = Double.compare(b.getValue(), a.getValue());
                    return cmp != 0 ? cmp : Long.compare(a.getKey(), b.getKey());
                })
                .map(Map.Entry::getKey)
                .toList();
    }

    /**
     * 两路融合的便捷重载。
     */
    public static List<Long> fuse(int k, List<Long> a, List<Long> b) {
        return fuse(k, List.of(a, b));
    }
}
