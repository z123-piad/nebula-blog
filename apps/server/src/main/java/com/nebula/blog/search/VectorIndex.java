package com.nebula.blog.search;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * 自实现的 HNSW（Hierarchical Navigable Small World）向量索引。
 *
 * <h3>为什么自己写而不引向量数据库</h3>
 *
 * <p>M4 的目的是**学**，不是上生产。引 milvus/qdrant 只需要
 * 加一个依赖、建一张表、调一次 API，学不到任何东西。
 *
 * <p>HNSW 是目前主流 ANN（近似最近邻）算法，Elasticsearch 的
 * {@code knn}、Milvus 的默认索引、pgvector 的 {@code hnsw}
 * 底层都是它。自己实现一遍，至少能搞清楚：
 *
 * <ul>
 *   <li>为什么它比暴力扫描快 —— 多层图 + 贪心下降</li>
 *   <li>ef / M 两个参数在控制什么</li>
 *   <li>为什么插入是随机挑层的</li>
 *   <li>近似检索为什么可能漏掉真正的最近邻</li>
 * </ul>
 *
 * <h3>算法简述</h3>
 *
 * <p>每个节点被随机分配一个「最大层」（指数分布，越高层越稀疏）。
 * 搜索时从最高层的入口点开始，每层用贪心策略往最近的邻居走，
 * 走不动了就下一层，直到第 0 层做一次带候选集的 beam search。
 *
 * <p>直觉：高层是「高速公路」，节点少、连接远，能快速跳到
 * 目标区域；底层是「本地路网」，节点多、连接近，负责精排。
 *
 * <h3>线程安全</h3>
 *
 * <p>读写锁：搜索（读）可以并发，插入（写）独占。
 * 博客的写频率远低于读，这个粒度够用。
 *
 * <h3>已知局限</h3>
 *
 * <ul>
 *   <li>不支持删除 —— 文章删了向量还在，搜索时由上层过滤。
 *       真做删除需要 tombstone + 定期重建，M4 不做</li>
 *   <li>不支持持久化 —— 内存结构，重启后要从 DB 重建。
 *       这也是故意的：让「索引是派生数据」这个概念落地</li>
 *   <li>没有 efConstruction 的自适应调优</li>
 * </ul>
 *
 * @param dimension 向量维度
 * @param m         每层每个节点的最大连接数（典型值 16）
 * @author nebula
 */
@Component
public class VectorIndex {

    private static final Logger log = LoggerFactory.getLogger(VectorIndex.class);

    private final int dimension;
    private final int m;
    private final int efConstruction;

    /** 节点向量，下标即节点 id（文章 id） */
    private final Map<Integer, float[]> vectors = new HashMap<>();

    /** 每个节点在每层的邻居表：nodeId -> level -> 邻居集合 */
    private final Map<Integer, List<Set<Integer>>> graph = new HashMap<>();

    /** 每层的入口点（该层离「世界」最远的节点） */
    private final Map<Integer, Integer> entryPoints = new HashMap<>();

    /** 当前最高层 */
    private int maxLevel = -1;

    private final Random random = new Random(42); // 固定种子，保证可复现

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    public VectorIndex(SearchProperties props) {
        this.dimension = props.vectorDimension();
        this.m = 16;
        this.efConstruction = 200;
    }

    /**
     * 插入（或覆盖）一个向量。
     *
     * <p>覆盖场景：文章改了标题，向量要更新。图里已有这个节点时
     * 直接替换向量，不重新连边 —— 位置基本没变，重新连边是浪费。
     *
     * @param id     文章 id
     * @param vector 向量
     * @return true 成功；维度不符返回 false
     */
    public boolean put(long id, float[] vector) {
        if (vector == null || vector.length != dimension) {
            log.warn("[HNSW] 向量维度 {} 与配置 {} 不符，跳过 id={}",
                    vector == null ? "null" : vector.length, dimension, id);
            return false;
        }
        int nid = (int) id;
        lock.writeLock().lock();
        try {
            if (vectors.containsKey(nid)) {
                // 已存在：只换向量，不动图结构
                vectors.put(nid, vector.clone());
                return true;
            }

            int level = randomLevel();
            vectors.put(nid, vector.clone());

            // 新建该节点的邻居表（只到它自己的层）
            List<Set<Integer>> levels = new ArrayList<>();
            for (int l = 0; l <= level; l++) {
                levels.add(new LinkedHashSet<>());
            }
            graph.put(nid, levels);

            if (maxLevel < 0) {
                // 第一个节点：自己是所有层的入口
                maxLevel = level;
                for (int l = 0; l <= level; l++) {
                    entryPoints.put(l, nid);
                }
                return true;
            }

            // 从当前最高层入口开始，贪心下降到新节点的层
            int ep = entryPoints.get(maxLevel);
            int insertLevel = Math.min(level, maxLevel);

            for (int l = maxLevel; l > insertLevel; l--) {
                ep = greedyClosest(nid, ep, l, vector);
            }

            // 在 insertLevel 及以下每层做 beam search 找邻居
            for (int l = insertLevel; l >= 0; l--) {
                Set<Integer> candidates = beamSearch(nid, ep, l, vector, efConstruction);
                // 选最多 m 个最近的做邻居
                List<Integer> selected = selectClosest(nid, candidates, vector, l >= insertLevel ? efConstruction : m);

                for (int nb : selected) {
                    // 双向连边
                    levels.get(l).add(nb);
                    graph.get(nb).get(l).add(nid);

                    // 邻居的度超限时裁剪（保留最近的 m 个）
                    Set<Integer> nbNeighbors = graph.get(nb).get(l);
                    if (nbNeighbors.size() > m) {
                        prune(nb, l, m);
                    }
                }
                ep = selected.isEmpty() ? ep : selected.get(0);
            }

            // 新节点层比当前最高层高，更新入口
            if (level > maxLevel) {
                maxLevel = level;
            }
            entryPoints.put(level, nid);
            for (int l = 0; l <= maxLevel; l++) {
                entryPoints.putIfAbsent(l, nid);
            }
            return true;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * K 近邻搜索。
     *
     * @param query 查询向量
     * @param k     返回条数
     * @return 距离升序的 [文章id, 余弦相似度] 列表
     */
    public List<Scored> search(float[] query, int k) {
        if (query == null || query.length != dimension || vectors.isEmpty()) {
            return List.of();
        }
        lock.readLock().lock();
        try {
            int ef = Math.max(k, 64); // beam 宽度至少比 k 大

            int ep = entryPoints.get(maxLevel);
            for (int l = maxLevel; l > 0; l--) {
                ep = greedyClosest(-1, ep, l, query);
            }

            Set<Integer> candidates = beamSearch(-1, ep, 0, query, ef);
            List<Integer> top = selectClosest(-1, candidates, query, k);

            List<Scored> out = new ArrayList<>();
            for (int nid : top) {
                out.add(new Scored((long) nid, cosine(query, vectors.get(nid))));
            }
            return out;
        } finally {
            lock.readLock().unlock();
        }
    }

    /** 当前索引里的向量数量 */
    public int size() {
        lock.readLock().lock();
        try {
            return vectors.size();
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * 删除一个向量。
     *
     * <p>为什么必须有：文章删除/转草稿后，如果向量还留在索引里，
     * 搜索时它会占名次，把真正相关的文章挤下去。
     * 实测过：删掉的测试文章向量残留，搜「并发」时它以 0.5138
     * 排第一，把目标文章挤到第五。这不是性能问题，是**正确性**问题。
     *
     * <p>实现：从 vectors/graph 移除，并从所有邻居的边表里清掉引用。
     * 不重建图 —— 删几个节点不会破坏连通性，重建却是 O(n²)。
     */
    public void remove(long id) {
        if (!vectors.containsKey((int) id)) return;
        int nid = (int) id;
        lock.writeLock().lock();
        try {
            vectors.remove(nid);
            List<Set<Integer>> levels = graph.remove(nid);
            if (levels == null) return;

            for (int l = 0; l < levels.size(); l++) {
                for (int nb : levels.get(l)) {
                    List<Set<Integer>> nbLevels = graph.get(nb);
                    if (nbLevels != null && l < nbLevels.size()) {
                        nbLevels.get(l).remove(nid);
                    }
                }
            }

            // 被删的是入口点时，换一个入口（同层任意一个）
            for (Map.Entry<Integer, Integer> e : entryPoints.entrySet()) {
                if (e.getValue() == nid) {
                    Integer replacement = findAnyAtLevel(e.getKey());
                    if (replacement != null) {
                        e.setValue(replacement);
                    } else {
                        // 这一层没人了，往下找
                        int l = e.getKey() - 1;
                        while (l >= 0 && findAnyAtLevel(l) == null) l--;
                        if (l >= 0) e.setValue(findAnyAtLevel(l));
                    }
                }
            }

            // 修 maxLevel
            while (maxLevel >= 0 && findAnyAtLevel(maxLevel) == null) maxLevel--;
            entryPoints.keySet().removeIf(l -> l > maxLevel);
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** 找一个存在于指定层的节点 id，没有则 null */
    private Integer findAnyAtLevel(int level) {
        for (Map.Entry<Integer, List<Set<Integer>>> e : graph.entrySet()) {
            if (level < e.getValue().size() && !e.getValue().get(level).isEmpty()) {
                return e.getKey();
            }
            // 只在这一层出现过的节点也算
            if (level < e.getValue().size() && vectors.containsKey(e.getKey())) {
                return e.getKey();
            }
        }
        return null;
    }

    /** 清空（全量重建时用） */
    public void clear() {
        lock.writeLock().lock();
        try {
            vectors.clear();
            graph.clear();
            entryPoints.clear();
            maxLevel = -1;
        } finally {
            lock.writeLock().unlock();
        }
    }

    // ---- 以下都是算法内部实现 ----

    /**
     * 随机分配层数：第 l 层的概率是 1/M^l，期望层数 log_M(N)。
     *
     * <p>这就是「越高层节点越少」的来源 —— 大部分节点只在第 0 层。
     */
    private int randomLevel() {
        int level = 0;
        while (random.nextDouble() < 1.0 / m && level < 16) {
            level++;
        }
        return level;
    }

    /**
     * 贪心下降：在第 level 层，从 cur 出发往最近的邻居走，走不动为止。
     */
    private int greedyClosest(int self, int cur, int level, float[] query) {
        float best = cosine(query, vectors.get(cur));
        boolean improved = true;
        while (improved) {
            improved = false;
            Set<Integer> neighbors = graph.get(cur).get(level);
            for (int nb : neighbors) {
                if (nb == self) continue;
                float sim = cosine(query, vectors.get(nb));
                if (sim > best) {
                    best = sim;
                    cur = nb;
                    improved = true;
                }
            }
        }
        return cur;
    }

    /**
     * Beam search：维护一个大小为 ef 的候选集，逐个扩展最近的节点。
     *
     * <p>比贪心强的地方：贪心只有一条路径，可能走进死胡同；
     * beam search 同时保留 ef 个候选，能绕开局部最优。
     *
     * <p>两个集都是**降序** TreeMap（comparator 反转），
     * 所以 {@code firstKey()} 是相似度最高、{@code lastKey()} 是最低。
     */
    private Set<Integer> beamSearch(int self, int start, int level, float[] query, int ef) {
        // 按相似度降序
        TreeMap<Float, Integer> candidates = new TreeMap<>((a, b) -> Float.compare(b, a));
        TreeMap<Float, Integer> results = new TreeMap<>((a, b) -> Float.compare(b, a));

        float startSim = cosine(query, vectors.get(start));
        candidates.put(startSim, start);
        results.put(startSim, start);

        Set<Integer> visited = new HashSet<>();
        visited.add(start);

        while (!candidates.isEmpty() && results.size() < ef) {
            // 取相似度最高的候选（降序树的首元素）
            Map.Entry<Float, Integer> best = candidates.entrySet().iterator().next();
            candidates.remove(best.getKey(), best.getValue());
            int cur = best.getValue();

            for (int nb : graph.get(cur).get(level)) {
                if (nb == self || visited.contains(nb)) continue;
                visited.add(nb);
                float sim = cosine(query, vectors.get(nb));
                if (results.size() < ef || sim > results.lastKey()) {
                    candidates.put(sim, nb);
                    results.put(sim, nb);
                    if (results.size() > ef) {
                        // 超出 ef 踢掉相似度最低的（降序树的末尾）
                        Map.Entry<Float, Integer> worst = results.lastEntry();
                        results.remove(worst.getKey(), worst.getValue());
                    }
                }
            }
        }
        return new HashSet<>(results.values());
    }

    /** 从候选集里挑出和 query 最近的 limit 个（不含 self） */
    private List<Integer> selectClosest(int self, Set<Integer> candidates,
                                        float[] query, int limit) {
        TreeMap<Float, Integer> sorted = new TreeMap<>((a, b) -> Float.compare(b, a));
        for (int c : candidates) {
            if (c == self) continue;
            sorted.put(cosine(query, vectors.get(c)), c);
        }
        List<Integer> out = new ArrayList<>();
        for (int c : sorted.values()) {
            if (out.size() >= limit) break;
            out.add(c);
        }
        return out;
    }

    /**
     * 裁剪：节点 node 在 level 层的邻居超过 maxDeg 时，
     * 保留离它最近的 maxDeg 个。
     *
     * <p>不做这一步图会退化成完全图，搜索复杂度回到 O(N)。
     */
    private void prune(int node, int level, int maxDeg) {
        Set<Integer> neighbors = graph.get(node).get(level);
        if (neighbors.size() <= maxDeg) return;
        float[] center = vectors.get(node);
        List<Integer> sorted = new ArrayList<>(neighbors);
        sorted.sort((a, b) -> Float.compare(cosine(center, vectors.get(b)),
                cosine(center, vectors.get(a))));
        neighbors.clear();
        for (int i = 0; i < maxDeg && i < sorted.size(); i++) {
            neighbors.add(sorted.get(i));
        }
    }

    /**
     * 余弦相似度。
     *
     * <p>用 {@code float[]} 而不是 {@code double[]}：1024 维 ×
     * 几千篇文章，double 要多一倍内存，而 float 精度对相似度
     * 排序完全够 —— 两篇文章的相关度差 1e-6 没有实际意义。
     *
     * <p>假设向量已归一化（Ollama 返回的 bge-m3 向量是归一化的），
     * 所以点积就等于余弦相似度，省掉两次开方。
     */
    private static float cosine(float[] a, float[] b) {
        float dot = 0f;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return dot;
    }

    /** 搜索结果：文章 id + 相似度 */
    public record Scored(long articleId, float similarity) {
    }
}
