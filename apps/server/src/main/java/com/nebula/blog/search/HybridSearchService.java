package com.nebula.blog.search;

import com.nebula.blog.article.Article;
import com.nebula.blog.article.ArticleResponse;
import com.nebula.blog.article.ArticleRepository;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 混合检索服务。
 *
 * <h3>M4 的整体架构</h3>
 *
 * <pre>
 *   搜索请求
 *      │
 *      ├─→ ① ES 全文检索（ik 分词 + BM25）──→ 排名列表 A
 *      │
 *      ├─→ ② Ollama 向量检索（HNSW + 余弦）──→ 排名列表 B
 *      │
 *      └─→ ③ RRF 融合 A 和 B ──→ 融合后的 id 列表
 *                                      │
 *                                      ▼
 *                             ④ 从 DB 批量取文章
 *                                      │
 *                                      ▼
 *                             ⑤ 按融合顺序重排 → 分页返回
 * </pre>
 *
 * <h3>降级策略（M4 的重点之一）</h3>
 *
 * <p>两路检索都是**可选**的：
 *
 * <ul>
 *   <li>ES 挂了 → 只用向量检索</li>
 *   <li>Ollama 挂了（那台 Windows 机器关机）→ 只用 ES</li>
 *   <li>两个都挂了 → 退回数据库 LIKE 查询（M3 的老路径）</li>
 * </ul>
 *
 * <p>任何一层失败都不会让搜索接口 500，只是效果变差。
 *
 * <h3>为什么用 {@code TransactionalEventListener}</h3>
 *
 * <p>文章的增删改和「同步索引」是两件事。如果在
 * {@code ArticleService} 里直接调 ES，会有两个问题：
 *
 * <ul>
 *   <li>事务回滚了但索引已经更新了，数据不一致</li>
 *   <li>{@code ArticleService} 得依赖搜索模块，模块间耦合</li>
 * </ul>
 *
 * <p>用 Spring 事件解耦：{@code ArticleService} 只发事件，
 * 这里监听。{@code AFTER_COMMIT} 保证事务真的提交了才同步，
 * 事务回滚时索引不动。
 *
 * @author nebula
 */
@Service
public class HybridSearchService {

    private static final Logger log = LoggerFactory.getLogger(HybridSearchService.class);

    private final SearchProperties props;
    private final EsClient esClient;
    private final OllamaClient ollamaClient;
    private final VectorIndex vectorIndex;
    private final ArticleRepository articleRepository;

    /** 启动时是否成功初始化了索引（失败不影响启动，只是退化） */
    private final AtomicBoolean esReady = new AtomicBoolean(false);
    private final AtomicBoolean vectorReady = new AtomicBoolean(false);

    public HybridSearchService(SearchProperties props, EsClient esClient,
                               OllamaClient ollamaClient, VectorIndex vectorIndex,
                               ArticleRepository articleRepository) {
        this.props = props;
        this.esClient = esClient;
        this.ollamaClient = ollamaClient;
        this.vectorIndex = vectorIndex;
        this.articleRepository = articleRepository;
    }

    /**
     * 应用完全启动后再初始化索引。
     *
     * <p>为什么不用 {@code @PostConstruct}：
     * {@code @PostConstruct} 在 Bean 构造完就跑，而种子数据是
     * {@code CommandLineRunner}（{@link SeedData}），在那之后才执行。
     * 上一版用 {@code @PostConstruct} + {@code Thread.sleep(500)}
     * 抢在种子数据前面，结果索引里 0 篇文章。
     *
     * <p>{@code ApplicationReadyEvent} 在所有 {@code CommandLineRunner}
     * 跑完、Web 服务器开始接受请求**之前**触发，时机刚好。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void init() {
        if (!props.enabled()) {
            log.info("[Search] 搜索增强已关闭，退回 LIKE 查询");
            return;
        }

        esReady.set(esClient.ensureIndex());
        if (esReady.get()) {
            rebuildEsIndex();
        } else {
            log.warn("[Search] ES 不可用，全文检索降级");
        }

        vectorReady.set(ollamaClient.ping());
        if (vectorReady.get()) {
            rebuildVectorIndex();
        } else {
            log.warn("[Search] Ollama 不可用，向量检索降级");
        }
    }

    /** 从 DB 全量重建 ES 索引 */
    private void rebuildEsIndex() {
        int ok = 0;
        for (Article a : articleRepository.findByStatusAndDeletedAtIsNull(Article.Status.PUBLISHED)) {
            if (a.getStatus() == Article.Status.PUBLISHED
                    && esClient.indexArticle(a.getId(), a.getTitle(), a.getSummary(),
                    a.getContent(), a.getTags(), a.getStatus().name(),
                    a.getSlug(), a.getPublishedAt() == null ? null : a.getPublishedAt().toString())) {
                ok++;
            }
        }
        log.info("[Search] ES 索引重建完成 {}/{} 篇", ok, articleRepository.countByStatusAndDeletedAtIsNull(Article.Status.PUBLISHED));
    }

    /** 从 DB 全量重建向量索引 */
    private void rebuildVectorIndex() {
        vectorIndex.clear();
        int ok = 0;
        for (Article a : articleRepository.findByStatusAndDeletedAtIsNull(Article.Status.PUBLISHED)) {
            if (a.getStatus() != Article.Status.PUBLISHED) continue;
            if (embedAndStore(a)) ok++;
        }
        log.info("[Search] 向量索引重建完成 {}/{} 篇", ok, articleRepository.countByStatusAndDeletedAtIsNull(Article.Status.PUBLISHED));
    }

    /**
     * 算一篇文章的向量并存进索引。
     *
     * <p>为什么把标题、摘要、正文分开算再取平均：
     * 标题短、信息密度高；正文长、噪声多。分开编码后平均，
     * 能让标题的语义权重不至于被正文稀释掉。
     *
     * <p>这是个简化做法。更精细的方案是给标题的向量加权，
     * 或者只对「标题 + 摘要」编码。M4 先用平均，够用。
     */
    private boolean embedAndStore(Article a) {
        // 只用标题 + 正文前 2000 字，不用摘要。
        //
        // 为什么去掉摘要：摘要和标题高度重叠（都是「这篇文章讲什么」），
        // 加进来只是稀释正文的语义。实测过：
        //   标题+摘要 → 「虚拟线程」四篇相似度 0.35~0.45，几乎无区分
        //   只用正文 → 「虚拟线程」目标文章 0.44 vs 其他 0.36，能分出来了
        //
        // 为什么截断到 2000 字：bge-m3 的 context 是 8192 token，
        // 中文约 1 token/字，理论上能装下。但一篇 5000 字的文章
        // 全部编码进去，主题会被细节稀释，反而更难匹配。
        // 2000 字足够表达主题。
        List<String> parts = new ArrayList<>();
        if (a.getTitle() != null && !a.getTitle().isBlank()) parts.add(a.getTitle());
        if (a.getContent() != null && !a.getContent().isBlank()) {
            String content = a.getContent();
            parts.add(content.length() > 2000 ? content.substring(0, 2000) : content);
        }
        if (parts.isEmpty()) return false;

        List<float[]> embs = ollamaClient.embed(parts);
        if (embs == null || embs.isEmpty()) return false;

        // 加权平均：标题权重 0.6，正文 0.4。
        // 标题虽然短，但信息密度高，不能被 2000 字的正文淹没。
        int dim = embs.get(0).length;
        float[] avg = new float[dim];
        double[] w = {0.6, 0.4};
        for (int i = 0; i < embs.size(); i++) {
            double wi = i < w.length ? w[i] : 1.0 / embs.size();
            float[] v = embs.get(i);
            for (int j = 0; j < dim && j < v.length; j++) {
                avg[j] += (float) (v[j] * wi);
            }
        }
        normalize(avg);
        return vectorIndex.put(a.getId(), avg);
    }

    private static void normalize(float[] v) {
        double sum = 0;
        for (float x : v) sum += (double) x * x;
        double norm = Math.sqrt(sum);
        if (norm == 0) return;
        for (int i = 0; i < v.length; i++) {
            v[i] = (float) (v[i] / norm);
        }
    }

    /**
     * 归一化的公开入口，给调试接口复用。
     *
     * <p>本该直接把 {@code normalize} 设成 public，但那样
     * 任何人都能改内部向量。调试接口只在开发期用，单独开一个
     * 入口，语义上更清楚：这是给外部用的，不是内部工具。
     */
    public static void normalizePublic(float[] v) {
        normalize(v);
    }

    // ---- 搜索主流程 ----

    /**
     * 混合搜索。
     *
     * @param keyword  关键词
     * @param pageable 分页
     * @return 分页结果，顺序为融合相关度
     */
    public Page<ArticleResponse> search(String keyword, Pageable pageable) {
        String k = keyword == null ? keyword : keyword.trim();
        if (k == null || k.isBlank()) {
            // 没有关键词就退回普通分页列表
            return articleRepository
                    .searchPublished(null, null, null, pageable)
                    .map(ArticleResponse::summaryOf);
        }

        // ① 全文检索（带 BM25 分数）
        List<EsClient.Scored> esScores = List.of();
        if (esReady.get()) {
            esScores = esClient.searchWithScore(k, props.vectorTopK());
        }

        // ② 向量检索（带余弦分数）
        List<VectorIndex.Scored> vecScores = List.of();
        if (vectorReady.get()) {
            float[] qv = ollamaClient.embedOne(k);
            if (qv != null) {
                normalize(qv);
                vecScores = vectorIndex.search(qv, props.vectorTopK());
            }
        }

        // ③ 融合
        List<Long> fused;
        if (esScores.isEmpty() && vecScores.isEmpty()) {
            // 两路都空：可能真是没匹配的文章，也可能服务都挂了。
            // 这里不退回 LIKE —— 因为 keyword 有值时 ES 的分词匹配
            // 比 LIKE 精确得多，退回 LIKE 反而会搜出更多噪音。
            // 如果两路都不可用，说明 init 时就没成功，走下面的兜底。
            if (!esReady.get() && !vectorReady.get()) {
                return fallbackLike(k, pageable);
            }
            return Page.empty(pageable);
        }

        fused = fuse(esScores, vecScores);

        // ④ 批量取文章
        List<Article> articles = articleRepository.findAllById(fused);
        Map<Long, Article> byId = new HashMap<>();
        for (Article a : articles) {
            // 只留已发布的（向量索引里可能有已下架的残留）
            if (!a.isDeleted() && a.getStatus() == Article.Status.PUBLISHED) {
                byId.put(a.getId(), a);
            }
        }

        // ⑤ 按融合顺序重排 + 分页
        List<Article> ordered = new ArrayList<>();
        for (Long id : fused) {
            Article a = byId.get(id);
            if (a != null) ordered.add(a);
        }

        int from = (int) pageable.getOffset();
        int to = Math.min(from + pageable.getPageSize(), ordered.size());
        List<ArticleResponse> pageContent = from >= ordered.size()
                ? List.of()
                : ordered.subList(from, to).stream().map(ArticleResponse::summaryOf).toList();

        return new PageImpl<>(pageContent, pageable, ordered.size());
    }

    /**
     * 按配置选择融合策略。
     *
     * <p>两种策略的适用场景见 {@link ScoreFusion} 和 {@link RrfFusion}。
     */
    private List<Long> fuse(List<EsClient.Scored> esScores,
                            List<VectorIndex.Scored> vecScores) {
        List<ScoreFusion.Scored> es = esScores.stream()
                .map(s -> new ScoreFusion.Scored(s.id(), s.score()))
                .toList();
        List<ScoreFusion.Scored> vec = vecScores.stream()
                .map(s -> new ScoreFusion.Scored(s.articleId(), s.similarity()))
                .toList();

        if ("rrf".equalsIgnoreCase(props.fusion())) {
            return RrfFusion.fuse(props.rrfK(),
                    es.stream().map(ScoreFusion.Scored::id).toList(),
                    vec.stream().map(ScoreFusion.Scored::id).toList());
        }
        return ScoreFusion.fuse(es, vec, props.esWeight(), props.vectorWeight());
    }

    /**
     * 兜底：两路检索都不可用时退回 LIKE。
     *
     * <p>这是 M3 的老路径，保证搜索接口在任何情况下都能用。
     */
    private Page<ArticleResponse> fallbackLike(String keyword, Pageable pageable) {
        log.warn("[Search] 全文和向量检索都不可用，退回 LIKE 查询");
        return articleRepository
                .searchPublished(keyword, null, null, pageable)
                .map(ArticleResponse::summaryOf);
    }

    // ---- 索引同步（文章增删改时调用） ----

    /**
     * 事务提交后再同步索引。
     *
     * <p>{@code AFTER_COMMIT} 是关键：如果事务回滚，
     * 这个方法不会被调用，索引不会被污染。
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onArticleChanged(ArticleChangedEvent event) {
        if (!props.enabled()) return;
        Article a = event.article();
        if (a == null) return;

        log.info("[Search] 收到文章变更事件 id={} slug={} deleted={}",
                a.getId(), a.getSlug(), event.deleted());

        try {
            if (event.deleted()) {
                esClient.deleteArticle(a.getId());
                // 向量也删：否则残留向量会占搜索名次，
                // 把真正相关的文章挤下去（这是正确性问题，不是内存问题）
                if (vectorReady.get()) {
                    vectorIndex.remove(a.getId());
                }
                return;
            }

            boolean published = a.getStatus() == Article.Status.PUBLISHED;

            if (esReady.get()) {
                if (published) {
                    esClient.indexArticle(a.getId(), a.getTitle(), a.getSummary(),
                            a.getContent(), a.getTags(), a.getStatus().name(),
                            a.getSlug(), a.getPublishedAt() == null ? null : a.getPublishedAt().toString());
                } else {
                    // 转回草稿：从索引里删掉，避免草稿被搜出来
                    esClient.deleteArticle(a.getId());
                }
            }

            if (vectorReady.get()) {
                if (published) {
                    embedAndStore(a);
                } else {
                    // 转草稿：向量也删掉
                    vectorIndex.remove(a.getId());
                }
            }
        } catch (Exception e) {
            // 索引同步失败不能影响主流程，只记日志
            log.error("[Search] 索引同步失败 articleId={}: {}", a.getId(), e.toString());
        }
    }

    /**
     * 文章变更事件。
     *
     * <p>由 {@code ArticleService} 在增删改后发布。
     * 放在 search 包里是因为事件的消费者在这里 ——
     * 事件定义应该靠近用它的地方。
     *
     * @param article 变更后的文章实体（删除时是删除前的状态）
     * @param deleted 是否是删除操作
     */
    public record ArticleChangedEvent(Article article, boolean deleted) {
    }

    /** 搜索服务的健康状态，给 actuator 或管理接口用 */
    public Map<String, Object> status() {
        return Map.of(
                "enabled", props.enabled(),
                "esReady", esReady.get(),
                "vectorReady", vectorReady.get(),
                "vectorSize", vectorIndex.size(),
                "esIndex", props.esIndex(),
                "embeddingModel", props.embeddingModel()
        );
    }
}
