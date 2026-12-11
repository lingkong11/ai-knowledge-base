package com.ai.kb.conversation.application;

/**
 * 按行丢弃尾部低分 context 片段。ContextBuilder 按检索分值降序编号，
 * 因此从尾部删不会丢掉最高分依据。
 */
public class ContextTruncator {

    public record Result(String context, boolean truncated) {
    }

    public Result fit(String context, int maxChars) {
        if (context == null || context.isBlank()) {
            return new Result("", false);
        }
        if (context.length() <= maxChars) {
            return new Result(context, false);
        }
        StringBuilder kept = new StringBuilder();
        for (String line : context.split("\\R", -1)) {
            String candidate = kept.length() == 0 ? line : kept + "\n" + line;
            if (candidate.length() > maxChars) {
                break;
            }
            kept.setLength(0);
            kept.append(candidate);
        }
        return new Result(kept.toString(), true);
    }
}
