package com.ai.kb.rag.hybrid;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Day5 混合检索对外接口。URL 前缀 /rag-hybrid，与上午 /rag、下午 /rag-prod 完全隔离。
 */
@RestController
@RequestMapping("/rag-hybrid")
public class HybridRagController {

    private final Bm25Retriever bm25;
    private final VectorStore vectorStore;
    private final RrfFusion rrf;

    public HybridRagController(Bm25Retriever bm25,
                               @Qualifier("hybridVectorStore") VectorStore vectorStore,
                               RrfFusion rrf) {
        this.bm25 = bm25;
        this.vectorStore = vectorStore;
        this.rrf = rrf;
    }

    /** 单条查询：并排展示 BM25 / 向量 / RRF 三路 top3 */
    @GetMapping("/search")
    public String search(@RequestParam(defaultValue = "一线城市出差住宿费能报多少？") String q,
                         @RequestParam(defaultValue = "3") int topK) {
        List<Bm25Retriever.Hit> bmHits = bm25.search(q, topK);
        List<Document> bmDocs = bmHits.stream().map(Bm25Retriever.Hit::doc).collect(Collectors.toList());
        List<Document> vecDocs = vectorStore.similaritySearch(
            SearchRequest.builder().query(q).topK(topK).similarityThreshold(0.0).build());
        List<RrfFusion.Hit> fused = rrf.fuse(topK, bmDocs, vecDocs);

        StringBuilder sb = new StringBuilder().append("查询：").append(q).append("\n\n");
        sb.append("── BM25（稀疏/关键词）──\n");
        for (Bm25Retriever.Hit h : bmHits) {
            sb.append(String.format("  [%s] bm25=%.4f tenant=%s type=%s :: %s%n",
                h.id(), h.score(),
                h.doc().getMetadata().get("tenant_id"), h.doc().getMetadata().get("doc_type"),
                h.doc().getText().replace("\n", " ")));
        }
        sb.append("\n");
        sb.append("── 向量（稠密/语义）──\n").append(fmt(vecDocs)).append("\n");
        sb.append("── RRF 融合（k=").append(rrf.k()).append("）──\n");
        for (RrfFusion.Hit h : fused) {
            sb.append(String.format("  [%s] rrf=%.4f  tenant=%s type=%s :: %s%n",
                h.id(), h.score(),
                h.doc().getMetadata().get("tenant_id"),
                h.doc().getMetadata().get("doc_type"),
                h.doc().getText().replace("\n", " ")));
        }
        return sb.toString();
    }

    /** 金标准主集评估：20 条书面 query */
    @GetMapping("/evaluate")
    public String evaluate() {
        return evaluateSet("主集（20 条·书面表达）", GoldenSetEvaluator.goldenSet());
    }

    /** 挑战集评估：口语化改写，暴露 BM25 词面失配 */
    @GetMapping("/evaluate-challenge")
    public String evaluateChallenge() {
        return evaluateSet("挑战集（8 条·口语改写）", GoldenSetEvaluator.challengeSet());
    }

    private String evaluateSet(String title, List<GoldenSetEvaluator.GQ> gs) {
        GoldenSetEvaluator.Retriever bm = (q, k) -> GoldenSetEvaluator.fromBm25(bm25.search(q, k));
        GoldenSetEvaluator.Retriever vec = GoldenSetEvaluator.vectorRetriever(vectorStore);
        GoldenSetEvaluator.Retriever hybrid = (q, k) -> {
            List<Document> bmDocs = bm25.search(q, k).stream().map(Bm25Retriever.Hit::doc).collect(Collectors.toList());
            List<Document> vecDocs = vectorStore.similaritySearch(
                SearchRequest.builder().query(q).topK(k).similarityThreshold(0.0).build());
            return GoldenSetEvaluator.fromRrf(rrf.fuse(k, bmDocs, vecDocs));
        };
        return title + "\n" + GoldenSetEvaluator.report(gs, bm, vec, hybrid);
    }

    /** RRF k 参数敏感性（用挑战集，主集太简单看不出差异） */
    @GetMapping("/k-sensitivity")
    public String kSensitivity() {
        List<GoldenSetEvaluator.GQ> gs = GoldenSetEvaluator.challengeSet();
        StringBuilder sb = new StringBuilder("RRF k 参数敏感性（挑战集）\n");
        sb.append(String.format("%-8s %8s %8s%n", "k", "Hit@3", "Hit@5"));
        for (int k : new int[]{1, 10, 60, 100}) {
            RrfFusion f = new RrfFusion(k);
            GoldenSetEvaluator.Retriever h = (q, topk) -> {
                List<Document> bd = bm25.search(q, topk).stream().map(Bm25Retriever.Hit::doc).collect(Collectors.toList());
                List<Document> vd = vectorStore.similaritySearch(
                    SearchRequest.builder().query(q).topK(topk).similarityThreshold(0.0).build());
                return GoldenSetEvaluator.fromRrf(f.fuse(topk, bd, vd));
            };
            sb.append(String.format("k=%-5d %8.3f %8.3f%n", k,
                GoldenSetEvaluator.hitRate(gs, h, 3), GoldenSetEvaluator.hitRate(gs, h, 5)));
        }
        return sb.toString();
    }

    /** 看分词结果（教学用） */
    @GetMapping("/tokenize")
    public String tokenize(@RequestParam(defaultValue = "一线城市住宿费能报多少") String q) {
        return "query: " + q + "\ntokens: " + ChineseTokenizer.tokenize(q);
    }

    private String fmt(List<Document> docs) {
        if (docs.isEmpty()) return "  (无命中)\n";
        StringBuilder sb = new StringBuilder();
        for (Document d : docs) {
            sb.append(String.format("  [%s] score=%.4f tenant=%s type=%s :: %s%n",
                d.getId(), d.getScore() == null ? -1 : d.getScore(),
                d.getMetadata().get("tenant_id"), d.getMetadata().get("doc_type"),
                d.getText().replace("\n", " ")));
        }
        return sb.toString();
    }
}
