package com.ai.kb.conversation.domain;

import java.util.List;

/**
 * 把来源片段拼成编号 context，注入 prompt 的「检索到的制度片段」段。
 * 空来源降级为空串，让模型按「依据不足说不确定」的约束作答。
 */
public final class ContextBuilder {

    public String build(List<SourceRef> refs) {
        if (refs == null || refs.isEmpty()) {
            return "";
        }
        StringBuilder context = new StringBuilder();
        for (int i = 0; i < refs.size(); i++) {
            SourceRef ref = refs.get(i);
            if (i > 0) {
                context.append('\n');
            }
            context.append('[').append(i + 1).append("] ")
                    .append("(chunkId=").append(ref.chunkId())
                    .append(", docId=").append(ref.docId()).append(") ")
                    .append(ref.content());
        }
        return context.toString();
    }
}
