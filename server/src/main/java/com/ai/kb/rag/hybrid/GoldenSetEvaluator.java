package com.ai.kb.rag.hybrid;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.SearchRequest;

import java.util.*;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/**
 * Golden Set 评估器：用标注好的「问题 → 应命中文档」集合，量化检索质量。
 *
 * <p>指标：
 * <ul>
 *   <li>Hit Rate@K：K 条召回里是否包含正确答案（二值，关注"找不找得到"）。
 *   <li>MRR（Mean Reciprocal Rank）：正确答案排第几位，1/rank 的平均（关注"排得靠不靠前"）。
 * </ul>
 * 这是路线 Day5 下午的核心产出——没有评估基线，调 retrieval 就是盲调。
 */
public class GoldenSetEvaluator {

    /** 一条标注样本：问题 + 应命中的 doc_id */
    public record GQ(String question, String relevantId) {}

    /** 一条召回结果 */
    public record Hit(String id, double score) {}

    /** 检索器抽象：给定 query 和 topK，返回有序结果 */
    @FunctionalInterface
    public interface Retriever {
        List<Hit> search(String query, int topK);
    }

    // ── 主集：20 条（书面表达，词面与文档较接近）──────────────────
    public static List<GQ> goldenSet() {
        return List.of(
            new GQ("一线城市出差住宿费能报多少？", "d01"),
            new GQ("出差交通费怎么报销？", "d01"),
            new GQ("报销申请要在几天内提交？", "d01"),
            new GQ("出差每天餐饮补助多少钱？", "d02"),
            new GQ("餐饮补贴需要发票吗？", "d02"),
            new GQ("能不能打听同事的工资？", "d03"),
            new GQ("泄露薪资会有什么处分？", "d03"),
            new GQ("公司什么时候统一调薪？", "d04"),
            new GQ("调薪结果会公开吗？", "d04"),
            new GQ("入职多久开始有年假？", "d05"),
            new GQ("年假最多能休几天？", "d05"),
            new GQ("年假要提前几天申请？", "d05"),
            new GQ("上班几点打卡？", "d06"),
            new GQ("迟到几次会扣绩效？", "d06"),
            new GQ("入职配发电脑吗？", "d09"),
            new GQ("电脑损坏要赔偿吗？", "d09"),
            new GQ("内部资料能传到外网盘吗？", "d10"),
            new GQ("合作方出差住宿上限是多少？", "d07"),
            new GQ("采购超过多少要总经理审批？", "d08"),
            new GQ("t2 的报销时限是几天？", "d07")
        );
    }

    /** 挑战集：8 条口语化改写，词面与文档不重合，专门暴露 BM25 词面失配 */
    public static List<GQ> challengeSet() {
        return List.of(
            new GQ("出差住一晚酒店钱最多给报多少？", "d01"),
            new GQ("去外地办事车票钱能不能报？", "d01"),
            new GQ("出差吃饭一天补助多少钱？", "d02"),
            new GQ("同事挣多少钱我能打听吗？", "d03"),
            new GQ("工作干满多久才有休假？", "d05"),
            new GQ("休假要提前几天打招呼？", "d05"),
            new GQ("每天几点前得到公司？", "d06"),
            new GQ("新人入职给配电脑吗？", "d09")
        );
    }

    /** Hit Rate@K：K 条里命中正确答案的样本占比 */
    public static double hitRate(List<GQ> gs, Retriever r, int k) {
        if (gs.isEmpty()) return 0;
        int hit = 0;
        for (GQ g : gs) {
            List<Hit> res = r.search(g.question(), k);
            if (res.stream().anyMatch(h -> h.id().equals(g.relevantId()))) hit++;
        }
        return hit * 1.0 / gs.size();
    }

    /** MRR：正确答案倒数排名的均值（在 topN 内找不到记 0）*/
    public static double mrr(List<GQ> gs, Retriever r, int n) {
        if (gs.isEmpty()) return 0;
        double sum = 0;
        for (GQ g : gs) {
            List<Hit> res = r.search(g.question(), n);
            int rank = -1;
            for (int i = 0; i < res.size(); i++) {
                if (res.get(i).id().equals(g.relevantId())) { rank = i + 1; break; }
            }
            if (rank > 0) sum += 1.0 / rank;
        }
        return sum / gs.size();
    }

    /** 把 BM25 结果转成统一 Hit */
    public static List<Hit> fromBm25(List<Bm25Retriever.Hit> hs) {
        return hs.stream().map(h -> new Hit(h.id(), h.score())).collect(Collectors.toList());
    }

    /** 把框架 VectorStore 结果转成统一 Hit */
    public static Retriever vectorRetriever(VectorStore store) {
        return (query, topK) -> {
            List<Document> docs = store.similaritySearch(
                SearchRequest.builder().query(query).topK(topK).similarityThreshold(0.0).build());
            return docs.stream()
                .map(d -> new Hit(d.getId(), d.getScore() == null ? 0 : d.getScore()))
                .collect(Collectors.toList());
        };
    }

    /** 把 RRF 融合结果转成统一 Hit（评估只看 id 是否命中，分数已不影响排名） */
    public static List<Hit> fromRrf(List<RrfFusion.Hit> hs) {
        return hs.stream()
            .map(h -> new Hit(h.id(), h.score()))
            .collect(Collectors.toList());
    }

    /** 生成一份人类可读的评估报告 */
    public static String report(List<GQ> gs, Retriever bm25, Retriever vec, Retriever hybrid) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("样本数=%d%n", gs.size()));
        sb.append(String.format("%-10s %8s %8s %8s %8s%n", "方法", "Hit@1", "Hit@3", "Hit@5", "MRR@10"));
        row(sb, "BM25", gs, bm25);
        row(sb, "向量", gs, vec);
        row(sb, "RRF融合", gs, hybrid);
        return sb.toString();
    }

    private static void row(StringBuilder sb, String name, List<GQ> gs, Retriever r) {
        sb.append(String.format("%-10s %8.3f %8.3f %8.3f %8.3f%n",
            name, hitRate(gs, r, 1), hitRate(gs, r, 3), hitRate(gs, r, 5), mrr(gs, r, 10)));
    }
}
