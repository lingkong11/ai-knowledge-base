package com.ai.kb.rag.hybrid;

import org.springframework.ai.document.Document;

import java.util.*;
import java.util.stream.Collectors;

/**
 * BM25 稀疏检索器（自己实现，Spring AI 2.1 无内置 BM25）。
 *
 * <p>BM25 在 TF-IDF 基础上加了「词频饱和」与「长度归一化」，是关键词检索的经典基线。
 * 公式：score(Q,D) = Σ IDF(t) · [ tf(t,D)·(k1+1) ] / [ tf(t,D) + k1·(1-b+b·|D|/avgdl) ]
 *
 * <p>参数机理：
 * <ul>
 *   <li>k1（默认 1.5）：词频饱和点。越大，高频词越能继续加分；越小，tf 很快饱和。
 *   <li>b（默认 0.75）：长度归一化强度。1=完全按文档长度惩罚，0=不惩罚。
 * </ul>
 */
public class Bm25Retriever {

    /** 一条带分数的检索结果 */
    public record Hit(Document doc, double score) {
        public String id() { return doc.getId(); }
    }

    private final List<Document> docs;
    private final List<List<String>> docTokens;
    private final Map<String, Integer> df = new HashMap<>();   // document frequency：含该词的文档数
    private final double avgdl;                                  // 平均文档长度（token 数）
    private final double k1;
    private final double b;

    public Bm25Retriever(List<Document> docs) {
        this(docs, 1.5, 0.75);
    }

    public Bm25Retriever(List<Document> docs, double k1, double b) {
        this.docs = docs;
        this.k1 = k1;
        this.b = b;
        this.docTokens = new ArrayList<>();
        int totalLen = 0;
        for (Document d : docs) {
            List<String> ts = ChineseTokenizer.tokenize(d.getText());
            docTokens.add(ts);
            totalLen += ts.size();
            for (String t : new HashSet<>(ts)) df.merge(t, 1, Integer::sum);
        }
        this.avgdl = docs.isEmpty() ? 0 : totalLen / (double) docs.size();
    }

    /** Robertson/Sparck Jones IDF，平滑后恒为正 */
    public double idf(String term) {
        int n = docs.size();
        int dft = df.getOrDefault(term, 0);
        return Math.log(1 + (n - dft + 0.5) / (dft + 0.5));
    }

    /** 检索：返回按 BM25 分数降序的 topK */
    public List<Hit> search(String query, int topK) {
        List<String> qTokens = ChineseTokenizer.tokenize(query);
        Map<String, Long> qtf = qTokens.stream().collect(Collectors.groupingBy(t -> t, Collectors.counting()));
        List<Hit> hits = new ArrayList<>();
        for (int i = 0; i < docs.size(); i++) {
            List<String> dts = docTokens.get(i);
            Map<String, Long> dtf = dts.stream().collect(Collectors.groupingBy(t -> t, Collectors.counting()));
            double score = 0;
            for (Map.Entry<String, Long> e : qtf.entrySet()) {
                String t = e.getKey();
                long tf = dtf.getOrDefault(t, 0L);
                if (tf == 0) continue;                          // 不含该词则此项为 0
                double dl = dts.size();
                double denom = tf + k1 * (1 - b + b * dl / avgdl);
                score += idf(t) * (tf * (k1 + 1)) / denom;
            }
            if (score > 0) hits.add(new Hit(docs.get(i), score));
        }
        hits.sort(Comparator.comparingDouble((Hit h) -> h.score()).reversed());
        return hits.subList(0, Math.min(topK, hits.size()));
    }

    public double avgdl() { return avgdl; }
    public int docCount() { return docs.size(); }
}
