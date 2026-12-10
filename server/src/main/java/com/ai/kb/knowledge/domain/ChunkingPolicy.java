package com.ai.kb.knowledge.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 按段落边界优先切分，超长段落再做定长滑窗，保证切片不拦腰截断语义段落。
 */
public class ChunkingPolicy {

    public List<DocumentChunkDraft> chunk(String body, String title, int chunkSize, int overlap) {
        if (chunkSize <= 0 || overlap < 0 || overlap >= chunkSize) {
            throw new IllegalArgumentException("chunkSize 必须大于 0 且 overlap 小于 chunkSize");
        }
        List<DocumentChunkDraft> drafts = new ArrayList<>();
        for (String paragraph : splitParagraphs(body)) {
            if (paragraph.length() <= chunkSize) {
                drafts.add(new DocumentChunkDraft(drafts.size(), paragraph, title));
                continue;
            }
            int step = chunkSize - overlap;
            for (int start = 0; start < paragraph.length(); start += step) {
                int end = Math.min(start + chunkSize, paragraph.length());
                drafts.add(new DocumentChunkDraft(drafts.size(), paragraph.substring(start, end), title));
            }
        }
        if (drafts.isEmpty()) {
            drafts.add(new DocumentChunkDraft(0, title, title));
        }
        return drafts;
    }

    private List<String> splitParagraphs(String body) {
        List<String> paragraphs = new ArrayList<>();
        if (body == null || body.isBlank()) {
            return paragraphs;
        }
        for (String part : body.split("\\n+")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                paragraphs.add(trimmed);
            }
        }
        return paragraphs;
    }
}
