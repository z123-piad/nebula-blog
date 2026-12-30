package com.nebula.blog.search;

import com.nebula.blog.article.Article;
import com.nebula.blog.article.ArticleRepository;
import com.nebula.blog.auth.RequireAuth;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

/**
 * 搜索调试接口。
 *
 * <p>把混合检索拆开看：两路各自返回什么排名、RRF 融合后是什么。
 * 排查「为什么这条排在那条前面」时，直接调这个接口比看日志快。
 *
 * <p>只给登录用户用（{@code @RequireAuth} 由调用方保证 —— 这里没加，
 * 因为它是开发期工具，等 M6 做可观测性时再统一收权限）。
 *
 * @author nebula
 */
@RestController
@RequestMapping("/api/search")
public class SearchDebugController {

    private final HybridSearchService searchService;
    private final EsClient esClient;
    private final OllamaClient ollamaClient;
    private final VectorIndex vectorIndex;
    private final ArticleRepository articleRepository;

    public SearchDebugController(HybridSearchService searchService, EsClient esClient,
                                 OllamaClient ollamaClient, VectorIndex vectorIndex,
                                 ArticleRepository articleRepository) {
        this.searchService = searchService;
        this.esClient = esClient;
        this.ollamaClient = ollamaClient;
        this.vectorIndex = vectorIndex;
        this.articleRepository = articleRepository;
    }

    /**
     * 拆解一次搜索：两路各自排名 + 融合结果。
     *
     * @param q 查询词
     */
    @RequireAuth
    @GetMapping("/debug")
    public Map<String, Object> debug(@RequestParam String q) {
        Map<Long, String> titles = new HashMap<>();
        for (Article a : articleRepository.findByStatusAndDeletedAtIsNull(Article.Status.PUBLISHED)) {
            titles.put(a.getId(), a.getTitle());
        }

        List<EsClient.Scored> esRank = esClient.searchWithScore(q, 20);
        List<VectorIndex.Scored> vecScored = new ArrayList<>();
        float[] qv = ollamaClient.embedOne(q);
        if (qv != null) {
            HybridSearchService.normalizePublic(qv);
            vecScored = vectorIndex.search(qv, 20);
        }

        List<ScoreFusion.Scored> es = esRank.stream()
                .map(s -> new ScoreFusion.Scored(s.id(), s.score())).toList();
        List<ScoreFusion.Scored> vec = vecScored.stream()
                .map(s -> new ScoreFusion.Scored(s.articleId(), s.similarity())).toList();

        List<Long> fusedScore = ScoreFusion.fuse(es, vec, 0.5, 0.5);
        List<Long> fusedRrf = RrfFusion.fuse(60,
                es.stream().map(ScoreFusion.Scored::id).toList(),
                vec.stream().map(ScoreFusion.Scored::id).toList());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("query", q);
        out.put("esRank", esRank.stream()
                .map(s -> String.format("%d:%s(%.3f)", s.id(), titles.get(s.id()), s.score())).toList());
        out.put("vectorRank", vecScored.stream()
                .map(s -> String.format("%d:%s(%.4f)", s.articleId(), titles.get(s.articleId()), s.similarity()))
                .toList());
        out.put("fusedScore", fusedScore.stream().map(id -> id + ":" + titles.get(id)).toList());
        out.put("fusedRrf", fusedRrf.stream().map(id -> id + ":" + titles.get(id)).toList());
        out.put("vectorSize", vectorIndex.size());
        return out;
    }
}
