package com.ai.kb.evaluation.domain;

import java.util.List;

/**
 * 一次探测的三层结果：topK 可见、全部候选、被权限剔除的文档。
 * 三层并存是为了区分"没召回"与"召回后被过滤/被挤出 topK"。
 */
public record ProbeResult(List<String> topDocIds, List<String> allDocIds, List<String> filteredOutDocIds) {

    public ProbeResult {
        topDocIds = topDocIds == null ? List.of() : List.copyOf(topDocIds);
        allDocIds = allDocIds == null ? List.of() : List.copyOf(allDocIds);
        filteredOutDocIds = filteredOutDocIds == null ? List.of() : List.copyOf(filteredOutDocIds);
    }
}
