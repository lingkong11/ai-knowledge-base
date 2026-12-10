package com.ai.kb.knowledge.domain;

/**
 * 单文档入库结果。status 取 OK / FAILED，error 仅在 FAILED 时非空。
 */
public record IngestResult(String docId, String status, int chunkCount, String error) {

    public static IngestResult ok(String docId, int chunkCount) {
        return new IngestResult(docId, "OK", chunkCount, "");
    }

    public static IngestResult failed(String docId, String reason) {
        return new IngestResult(docId, "FAILED", 0, reason);
    }
}
