package com.ai.kb.config;

import java.util.Map;

/** 服务商预设：URL 与模型的默认值，避免用户手填出错。 */
public final class ProviderPreset {

    public record Llm(String url, String model) {}
    public record Emb(String url, String model, int dimension) {}

    private static final Map<String, Llm> LLM = Map.of(
            "deepseek", new Llm("https://api.deepseek.com/v1/chat/completions", "deepseek-chat"),
            "bailian", new Llm("https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions", "qwen-plus"),
            "openai", new Llm("https://api.openai.com/v1/chat/completions", "gpt-4o-mini"),
            "mock", new Llm("", "mock"));

    private static final Map<String, Emb> EMB = Map.of(
            "openai", new Emb("https://api.openai.com/v1/embeddings", "text-embedding-3-small", 1536),
            "bailian", new Emb("https://dashscope.aliyuncs.com/compatible-mode/v1/embeddings", "text-embedding-v3", 1024),
            "mock", new Emb("", "mock-embedding", 1536));

    private ProviderPreset() {}

    public static Llm llm(String key) {
        return LLM.getOrDefault(key == null ? "mock" : key.toLowerCase(), LLM.get("mock"));
    }

    public static Emb embedding(String key) {
        return EMB.getOrDefault(key == null ? "mock" : key.toLowerCase(), EMB.get("mock"));
    }

    public static boolean supports(String key) {
        return key != null && (LLM.containsKey(key.toLowerCase()) || EMB.containsKey(key.toLowerCase()));
    }
}
