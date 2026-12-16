package com.ai.kb.rag.hybrid;

import org.springframework.ai.document.Document;

import java.util.*;

/**
 * RRF（Reciprocal Rank Fusion，倒数排名融合）融合器——自己实现，Spring AI 2.1 无内置。
 *
 * <p>核心公式：RRF(d) = Σ_over_sources  1 / (k + rank_i(d))
 * <ul>
 *   <li>只用「排名」不用「分数」→ 天然规避 BM25 分数(可达几十)与余弦相似度(0~1)量纲不同的问题。
 *   <li>k（默认 60）：平滑常数。k 越大，头部名次优势越被抹平，融合越"民主"；
 *       k 越小越接近"只信第一名"。文献经验值 60。
 * </ul>
 *
 * <p>设计要点：某文档只在一路出现，只累加那一路的 1/(k+rank)；两路都靠前的文档分数最高——
 * 这就是"互补性"的数学表达。
 */
public class RrfFusion {

    public static final int DEFAULT_K = 60;

    /** 融合后的一条结果 */
    public record Hit(Document doc, double score) {
        public String id() { return doc.getId(); }
    }

    private final int k;

    public RrfFusion() { this(DEFAULT_K); }
    public RrfFusion(int k) { this.k = k; }

    /**
     * 融合多路已排序结果。
     *
     * @param topK  最终返回条数
     * @param lists 每路是按相关性降序排好的 Document 列表（谁第几名由列表下标决定）
     */
    @SafeVarargs
    public final List<Hit> fuse(int topK, List<Document>... lists) {
        Map<String, Double> score = new HashMap<>();
        Map<String, Document> docMap = new HashMap<>();
        for (List<Document> list : lists) {
            for (int i = 0; i < list.size(); i++) {
                Document d = list.get(i);
                int rank = i + 1;                                // rank 从 1 开始
                score.merge(d.getId(), 1.0 / (k + rank), Double::sum);
                docMap.putIfAbsent(d.getId(), d);
            }
        }
        List<Hit> out = new ArrayList<>();
        score.forEach((id, s) -> out.add(new Hit(docMap.get(id), s)));
        out.sort(Comparator.comparingDouble((Hit h) -> h.score()).reversed());
        return out.subList(0, Math.min(topK, out.size()));
    }

    public int k() { return k; }
}
