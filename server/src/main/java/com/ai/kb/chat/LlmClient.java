package com.ai.kb.chat;

public interface LlmClient {

    /** 问一句话，拿一句完整回答（非流式） */
    String chat(String userMessage);

    /** 当前接的是哪家供应商，方便日志观察 */
    String provider();

}
