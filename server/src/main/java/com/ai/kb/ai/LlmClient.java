package com.ai.kb.ai;

/**
 * 统一 LLM 客户端：屏蔽供应商协议差异，提供非流式文本生成能力。
 *
 * 供应商由 ModelConfigService 的当前配置决定（.env 基线 + DB 运行时覆盖）：
 * - bailian：Spring AI Alibaba 原生 DashScopeChatModel
 * - deepseek / openai：OpenAI 兼容 chat/completions 协议
 * - mock 或密钥缺失：本地演示文本，不发起网络调用
 */
public interface LlmClient {

    /**
     * 非流式生成。
     *
     * @param prompt 用户输入
     * @return 模型回答文本（演示模式返回可识别的演示文本）
     * @throws IllegalStateException 上游调用失败或配置错误
     */
    String chat(String prompt);

    /** 当前生效的供应商标识。 */
    String provider();

    /** 当前生效的模型标识。 */
    String model();
}
