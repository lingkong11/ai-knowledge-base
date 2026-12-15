package com.ai.kb.chat;

import java.util.List;

/**
 * Mock 适配器：不发网络请求，用本地假数据。
 * 三种回答各不相同，专门用来演示"同一个问题，模型每次回答不一样"。
 */
public class MockLlmClient implements LlmClient {

    private static final List<String> FAKE_ANSWERS = List.of(
            "你好！我是通义千问，很高兴为你服务。",
            "您好，我是 AI 助手，有什么可以帮您的吗？",
            "嗨～我是你的智能小伙伴，请问需要什么帮助？"
    );

    private int index = 0;

    @Override
    public String chat(String userMessage) {
        String answer = FAKE_ANSWERS.get(index % FAKE_ANSWERS.size());
        index++;
        return answer;
    }

    @Override
    public String provider() {
        return "mock（本地模拟，无需 API Key）";
    }
}
