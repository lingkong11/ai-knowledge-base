package com.ai.kb.knowledge.domain;

public interface BinaryFileStore {
    String save(String tenantId, String kbId, String docId, String fileName, byte[] bytes);
}
