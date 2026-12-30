package com.nebula.blog.search;

import java.util.*;

/**
 * 混合检索的结果融合。
 *
 * <h3>为什么要有两种融合策略</h3>
 *
 * <p>M4 一开始用的是 RRF（{@link RrfFusion}），实测发现一个问题：
 * 当两路检索返回的结果高度重合时（比如只有 4 篇文章，两路都返回全部 4 篇），
 * RRF 只看排名，而排名的差异几乎为零 —— 融合结果等于随便排。
 *
 * <p>RRF 的设计前提是「两路检索器质量相当、结果有差异」。
 * 我们的场景是：ES 做关键词匹配，向量做语义匹配，
 * 在小数据集上两者经常给出几乎相同的排序。
 *
 * <h3>分数归一化融合</h3>
 *
 * <p>另一种思路：把两路的分数各自归一化到 [0,1]，再加权相加。
 *
 * <pre>
 *   score(doc) = w_es * norm(es_score(doc)) + w_vec * norm(vec_score(doc))
 * </pre>
 *
 * <p>归一化用 min-max：{@code (x - min) / (max - min)}。
 * 这样两路的分数就可比了，而且保留了「差多少」的信息 ——
 * RRF 抹掉了这个信息。
 *
 * <h3>怎么选</h3>
 *
 * <p>两个都实现，配置项切换。RRF 对「两路差异大、数据量大」的场景更稳；
 * 分数融合对「两路重合、数据量小」的场景更灵敏。
 *
 * <p>默认用分数融合，因为我们的数据量（几十篇文章）和场景（两路都返回全量）
 * 正好是 RRF 的弱项。
 *
 * @author nebula
 */
public final class ScoreFusion {

    private ScoreFusion() {
    }

    /**
     * 按分数加权融合。
     *
     * @param esScores   ES 分数（BM25，未归一化）
     * @param vecScores  向量相似度（余弦，-1~1）
     * @param esWeight   ES 权重
     * @param vecWeight  向量权重
     * @return 融合后的 id 列表，分数降序
     */
    public static List<Long> fuse(List<Scored> esScores,
                                  List<Scored> vecScores,
                                  double esWeight, double vecWeight) {
        Map<Long, Double> merged = new HashMap<>();

        // 归一化后加权累加
        for (Scored s : normalize(esScores)) {
            merged.merge(s.id(), s.score() * esWeight, Double::sum);
        }
        for (Scored s : normalize(vecScores)) {
            merged.merge(s.id(), s.score() * vecWeight, Double::sum);
        }

        return merged.entrySet().stream()
                .sorted((a, b) -> {
                    int cmp = Double.compare(b.getValue(), a.getValue());
                    return cmp != 0 ? cmp : Long.compare(a.getKey(), b.getKey());
                })
                .map(Map.Entry::getKey)
                .toList();
    }

    /**
     * min-max 归一化到 [0,1]。
     *
     * <p>边界情况：
     * <ul>
     *   <li>空列表 → 空列表</li>
     *   <li>只有 1 个元素 → 给 1.0（它就是最好的）</li>
     *   <li>所有分数相同 → 全给 1.0（无法区分，都算好）</li>
     * </ul>
     */
    static List<Scored> normalize(List<Scored> scores) {
        if (scores.isEmpty()) return List.of();
        if (scores.size() == 1) return List.of(new Scored(scores.get(0).id(), 1.0));

        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (Scored s : scores) {
            min = Math.min(min, s.score());
            max = Math.max(max, s.score());
        }
        if (max - min < 1e-12) {
            // 全部相同，无法区分
            return scores.stream().map(s -> new Scored(s.id(), 1.0)).toList();
        }

        List<Scored> out = new ArrayList<>(scores.size());
        for (Scored s : scores) {
            out.add(new Scored(s.id(), (s.score() - min) / (max - min)));
        }
        return out;
    }

    /** 带分数的检索结果 */
    public record Scored(long id, double score) {
    }
}
