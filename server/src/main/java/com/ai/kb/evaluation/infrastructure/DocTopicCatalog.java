package com.ai.kb.evaluation.infrastructure;

import java.util.Map;

/**
 * 离线评估用的文档主题标签，相当于文档标题。全局静态，不按 Golden Case 定制，
 * 避免把标注答案泄漏进重排打分。
 */
public final class DocTopicCatalog {

    private static final Map<String, String> TOPICS = Map.ofEntries(
            Map.entry("doc-travel", "差旅报销标准住宿交通差旅费"),
            Map.entry("doc-expense", "费用报销单附件报销流程"),
            Map.entry("doc-invoice", "发票丢失电子发票报销"),
            Map.entry("doc-leave", "年假病假请假天数计算"),
            Map.entry("doc-attendance", "加班调休迟到扣款考勤"),
            Map.entry("doc-performance", "绩效考核周期试用期考核标准"),
            Map.entry("doc-procurement", "采购申请额度供应商准入"),
            Map.entry("doc-contract", "合同盖章流程签署"),
            Map.entry("doc-confidential", "保密协议签署要求"),
            Map.entry("doc-security", "信息安全保密规定"),
            Map.entry("doc-office", "办公用品领用办公环境"),
            Map.entry("doc-meal", "餐费 meal 报销标准"),
            Map.entry("doc-policy", "公司通用制度政策"),
            Map.entry("doc-finance", "财务制度付款规范"),
            Map.entry("doc-hr", "人力资源人事制度"));

    private DocTopicCatalog() {
    }

    public static String topicOf(String docId) {
        return TOPICS.getOrDefault(docId, docId);
    }
}
